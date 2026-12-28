package de.enessosa.testing;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map.Entry;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/** Leitet eine vorsichtige Start-Config aus dem Repo ab. Aus der Prod-.env wird nichts übernommen. */
public final class DefaultConfig {

    private static final List<String> COMPOSE_NAMES =
        List.of("compose.yaml", "compose.yml", "docker-compose.yaml", "docker-compose.yml");
    private static final List<String> WEB_NAMES = List.of("frontend", "web", "app");
    private static final Path PROD_ROOT = Path.of("/srv");

    record Prod(Path env, Integer port) { }

    private DefaultConfig() { }

    /** Legt die Config an und gibt ihren Inhalt zurück. */
    public static String create(String key, Path target) {
        Shell.Result result = Shell.capture(false, "gh", "repo", "view", key, "--json",
            "nameWithOwner,defaultBranchRef");
        if (!result.ok()) {
            throw new UserError("Repo '" + key + "' gibt es auf deinem GitHub-Account nicht");
        }
        try {
            JsonNode repo = new ObjectMapper().readTree(result.output());
            String name = repo.path("nameWithOwner").asText();
            String branch = repo.path("defaultBranchRef").path("name").asText();
            if (branch.isEmpty()) {
                throw new UserError(name + " ist noch leer");
            }
            Checkout checkout = Checkout.fetch(key, name, branch);
            String yaml = render(name, branch, checkout.dir(), findProd(key));
            Files.createDirectories(target.getParent());
            Files.writeString(target, yaml);
            RepoConfig.load(target);
            return yaml;
        } catch (IOException e) {
            throw new UserError("Config konnte nicht angelegt werden: " + e.getMessage());
        }
    }

    static String render(String repo, String branch, Path checkout, Prod prod) throws IOException {
        StringBuilder yaml = new StringBuilder("repo: " + repo + "\nbranch: " + branch + "\n");
        Optional<Path> compose = findCompose(checkout);
        String web;
        String envService;
        int port;
        Integer published = null;
        if (compose.isPresent()) {
            JsonNode services = RepoConfig.YAML.readTree(compose.get().toFile()).path("services");
            web = pickWeb(services);
            JsonNode mapping = services.path(web).path("ports").path(0);
            port = containerPort(mapping);
            published = publishedPort(mapping);
            envService = services.has("backend") ? "backend" : web;
            yaml.append("compose: ").append(checkout.relativize(compose.get())).append('\n');
        } else if (Files.isRegularFile(checkout.resolve("Dockerfile"))) {
            String dockerfile = Files.readString(checkout.resolve("Dockerfile"));
            web = "app";
            envService = web;
            port = instruction(dockerfile, "EXPOSE\\s+(\\d+)").map(Integer::parseInt).orElse(8080);
            yaml.append("# keine Compose-Datei mit build im Repo, deshalb stehen die Services hier\n")
                .append("services:\n  app:\n    build: .\n");
            instruction(dockerfile, "VOLUME\\s+\\[?\"?(/[^\\s\",\\]]+)").ifPresent(path ->
                // Bei Compose-Dateien kommen die Volumes aus dem Repo, hier aus dem Dockerfile
                yaml.append("    volumes:\n      - type: volume\n        source: data\n        target: ")
                    .append(path).append('\n'));
        } else {
            throw new UserError(repo + " hat weder eine Compose-Datei mit build noch ein Dockerfile");
        }

        int prodPort = prod.port() != null ? prod.port() : published != null ? published : port;
        yaml.append("web:\n  service: ").append(web).append("\n  port: ").append(port).append('\n');
        yaml.append("# das Testsystem läuft auf prod_port + 1\nprod_port: ").append(prodPort).append('\n');
        yaml.append("env_services: [").append(envService).append("]\n");
        if (prod.env() != null) {
            yaml.append("prod_env: ").append(prod.env()).append('\n');
            yaml.append("# Nur eintragen, was im Testsystem keinen Schaden anrichtet (keine Prod-DB, kein Mailversand).\n")
                .append("# Vorhanden: ").append(String.join(", ", EnvFile.read(prod.env()).keySet())).append('\n');
        }
        yaml.append("env_allow: []\nenv_override: {}\n");
        yaml.append("# status leer = jeder HTTP-Code unter 500 gilt als gestartet\n")
            .append("health:\n  path: /\n  status: []\n");
        return yaml.toString();
    }

    /** Sucht im Hauptordner und eine Ebene darunter nach einer Compose-Datei, die selbst baut. */
    private static Optional<Path> findCompose(Path checkout) throws IOException {
        List<Path> dirs;
        try (Stream<Path> children = Files.list(checkout)) {
            dirs = Stream.concat(Stream.of(checkout),
                children.filter(Files::isDirectory).filter(d -> !d.getFileName().toString().startsWith(".")).sorted())
                .toList();
        }
        for (Path dir : dirs) {
            for (String name : COMPOSE_NAMES) {
                Path file = dir.resolve(name);
                if (Files.isRegularFile(file) && RepoConfig.YAML.readTree(file.toFile()).path("services")
                    .findValue("build") != null) {
                    return Optional.of(file);
                }
            }
        }
        return Optional.empty();
    }

    private static String pickWeb(JsonNode services) {
        for (String name : WEB_NAMES) {
            if (services.path(name).has("ports")) {
                return name;
            }
        }
        for (Entry<String, JsonNode> service : services.properties()) {
            if (service.getValue().has("ports") && service.getValue().has("build")) {
                return service.getKey();
            }
        }
        throw new UserError("In der Compose-Datei veröffentlicht kein gebauter Service einen Port. "
            + "Die Config muss von Hand angelegt werden, siehe README.");
    }

    static int containerPort(JsonNode mapping) {
        String value = mapping.isObject() ? mapping.path("target").asText() : mapping.asText();
        Matcher m = Pattern.compile("(\\d+)(?:/\\w+)?$").matcher(value);
        if (!m.find()) {
            throw new UserError("Port '" + value + "' in der Compose-Datei nicht lesbar");
        }
        return Integer.parseInt(m.group(1));
    }

    private static Integer publishedPort(JsonNode mapping) {
        String value = mapping.isObject() ? mapping.path("published").asText() + ":0" : mapping.asText();
        Matcher m = Pattern.compile("(\\d+)}?:\\d+(?:/\\w+)?$").matcher(value);
        return m.find() ? Integer.valueOf(m.group(1)) : null;
    }

    private static Optional<String> instruction(String dockerfile, String regex) {
        Matcher m = Pattern.compile("(?mi)^\\s*" + regex).matcher(dockerfile);
        String last = null;
        while (m.find()) {
            last = m.group(1);
        }
        return Optional.ofNullable(last);
    }

    /** Sucht das Prod-System unter /srv, z. B. study.io in /srv/studyio. */
    private static Prod findProd(String key) throws IOException {
        Path env = null;
        Integer port = null;
        try (Stream<Path> dirs = Files.list(PROD_ROOT)) {
            env = dirs.filter(d -> normalize(d.getFileName().toString()).equals(normalize(key)))
                .map(d -> d.resolve(".env")).filter(Files::isReadable).findFirst().orElse(null);
        }
        String containers = Shell.output("docker", "ps", "--format",
            "{{.Label \"com.docker.compose.project.working_dir\"}}\t{{.Label \"testing.repo\"}}\t{{.Ports}}");
        for (String line : containers.lines().toList()) {
            String[] parts = line.split("\t", -1);
            Path dir = Path.of(parts[0]).getFileName();
            Matcher m = Pattern.compile(":(\\d+)->").matcher(parts[2]);
            if (parts[1].isEmpty() && dir != null && normalize(dir.toString()).equals(normalize(key)) && m.find()) {
                port = Integer.valueOf(m.group(1));
            }
        }
        return new Prod(env, port);
    }

    private static String normalize(String name) {
        return name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }
}
