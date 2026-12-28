package de.enessosa.testing;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/** A test system as Compose project {@code <repo>-test}. */
public class TestSystem {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Duration START_TIMEOUT = Duration.ofMinutes(3);
    private static final Path ROOT = Path.of("/");

    private final String key;
    private final String project;

    public TestSystem(String key) {
        this.key = key;
        this.project = key.replace('.', '-') + "-test";
    }

    public void refresh(RepoConfig config, String branch) {
        try (FileChannel channel = openLock(); FileLock lock = channel.tryLock()) {
            if (lock == null) {
                throw new UserError("A refresh of " + key + " is already running");
            }
            deploy(config, branch);
        } catch (IOException e) {
            throw new UserError("Cannot use the lock file: " + e.getMessage());
        }
    }

    private void deploy(RepoConfig config, String branch) {
        Map<String, String> prodVars = EnvFile.read(config.prodEnv());
        int port = config.testPort(prodVars);
        Map<String, String> env = selectEnv(config, prodVars);
        checkPort(port);

        Checkout checkout = Checkout.fetch(key, config.repo(), branch);
        String commit = checkout.describe();
        System.out.println("Deploying " + config.repo() + " " + branch + ": " + commit);

        Compose compose = resolve(config, checkout, env);
        new ComposeTransformer(checkout.dir(), config).apply(compose.content(), port, env, Map.of(
            "testing.repo", key,
            "testing.branch", branch,
            "testing.commit", commit.split(" ")[0],
            "testing.port", String.valueOf(port)));

        compose.run("build");
        // force-recreate: otherwise nginx keeps using the old backend IP
        compose.run("up", "-d", "--force-recreate", "--remove-orphans");
        Optidash.standard().sync();
        String host = compose.content().path("services").path(config.web().service()).path("ports").path(0)
            .path("host_ip").asText("");
        waitHealthy(config.health(), URI.create("http://"
            + (host.isEmpty() || host.equals("0.0.0.0") ? "127.0.0.1" : host) + ":" + port + config.health().path()));

        // only clean up old images of this project
        Shell.capture(false, "docker", "image", "prune", "-f", "--filter",
            "label=com.docker.compose.project=" + project);
        System.out.println("Ready: http://" + (host.isEmpty() || host.equals("0.0.0.0") ? hostname() : host)
            + ":" + port);
    }

    static Map<String, String> selectEnv(RepoConfig config, Map<String, String> prodVars) {
        Map<String, String> env = new HashMap<>();
        for (String name : config.envAllow()) {
            if (prodVars.containsKey(name)) {
                env.put(name, prodVars.get(name));
            } else {
                System.err.println("Warning: " + name + " is missing in " + config.prodEnv());
            }
        }
        env.putAll(config.envOverride());
        TreeSet<String> skipped = new TreeSet<>(prodVars.keySet());
        skipped.removeAll(env.keySet());
        if (!skipped.isEmpty()) {
            System.out.println("Not taken from the production .env: " + String.join(", ", skipped));
        }
        return env;
    }

    private void checkPort(int port) {
        String owner = Shell.output("docker", "ps", "--filter", "publish=" + port, "--format",
            "{{.Label \"com.docker.compose.project\"}}");
        if (owner.equals(project)) {
            return;
        }
        try (ServerSocket socket = new ServerSocket()) {
            socket.setReuseAddress(true);
            socket.bind(new InetSocketAddress(port));
        } catch (IOException e) {
            throw new UserError("Port " + port + " is already in use" + (owner.isEmpty() ? "" : " by " + owner));
        }
    }

    /** Compose config that is only passed through stdin, so that no secrets are written to disk. */
    private record Compose(List<String> command, Map<String, String> env, ObjectNode content) {

        void run(String... args) {
            List<String> full = new ArrayList<>(command);
            full.addAll(List.of("-f", "-"));
            full.addAll(List.of(args));
            if (!Shell.start(full, ROOT, env, content.toString(), false, true).ok()) {
                throw new UserError("docker compose " + args[0] + " failed");
            }
        }
    }

    private Compose resolve(RepoConfig config, Checkout checkout, Map<String, String> env) {
        Path file = checkout.dir().resolve(config.compose() == null ? "compose.yaml" : config.compose()).normalize();
        if (config.compose() != null && !(file.startsWith(checkout.dir()) && Files.isRegularFile(file))) {
            throw new UserError("Compose file " + config.compose() + " does not exist on this branch");
        }
        List<String> command = List.of("docker", "compose", "-p", project, "--project-directory",
            file.getParent().toString(), "--env-file", "/dev/null");
        Map<String, String> processEnv = cleanEnvironment();
        processEnv.putAll(env);

        List<String> full = new ArrayList<>(command);
        full.addAll(List.of("-f", config.compose() == null ? "-" : file.toString(), "config", "--format", "json"));
        String stdin = config.compose() == null
            ? inlineCompose(config.services()).toString() : "";
        Shell.Result result = Shell.start(full, ROOT, processEnv, stdin, true, true);
        if (!result.ok()) {
            throw new UserError("Cannot resolve the Compose file. Add missing variables to env_override.");
        }
        try {
            return new Compose(command, processEnv, (ObjectNode) JSON.readTree(result.output()));
        } catch (JsonProcessingException e) {
            throw new UserError("Unexpected output of docker compose config");
        }
    }

    /** Compose requires named volumes to be declared at the top level as well. */
    static ObjectNode inlineCompose(JsonNode services) {
        ObjectNode compose = JSON.createObjectNode();
        compose.set("services", services);
        for (JsonNode service : services) {
            for (JsonNode volume : service.path("volumes")) {
                if (volume.path("type").asText().equals("volume") && volume.hasNonNull("source")) {
                    compose.withObjectProperty("volumes").putObject(volume.path("source").asText());
                }
            }
        }
        return compose;
    }

    /** Only what Docker itself needs: shell variables must not leak into the test system. */
    private static Map<String, String> cleanEnvironment() {
        Map<String, String> env = new HashMap<>();
        System.getenv().forEach((name, value) -> {
            if (List.of("PATH", "HOME", "USER", "LANG", "TERM").contains(name) || name.startsWith("DOCKER_")
                || name.startsWith("XDG_")) {
                env.put(name, value);
            }
        });
        return env;
    }

    private void waitHealthy(RepoConfig.Health health, URI uri) {
        long deadline = System.nanoTime() + START_TIMEOUT.toNanos();
        int code = 0;
        try (HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build()) {
            HttpRequest request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(5)).build();
            while (System.nanoTime() < deadline) {
                try {
                    code = client.send(request, BodyHandlers.discarding()).statusCode();
                } catch (IOException e) {
                    code = 0;
                }
                if (health.accepts(code)) {
                    return;
                }
                Thread.sleep(2000);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new UserError("aborted");
        }
        run("ps", "-a");
        run("logs", "--tail", "60");
        throw new UserError(uri + " does not respond as expected (HTTP " + code + "). If the test database does not match the "
            + "migrations (e.g. after switching branches), run: testing reset-db " + key + ", then testing refresh "
            + key);
    }

    /** Runs a Compose command on the existing project, without a Compose file. */
    public int run(String... args) {
        List<String> full = new ArrayList<>(List.of("docker", "compose", "-p", project));
        full.addAll(List.of(args));
        // run in /, otherwise Compose picks up a file from the current directory
        return Shell.start(full, ROOT, null, null, false, true).exitCode();
    }

    /** Removes the containers and keeps the data. */
    public int stop() {
        int exit = run("down");
        Optidash.standard().sync();
        return exit;
    }

    public int deleteData() {
        int exit = run("down", "--volumes");
        Optidash.standard().sync();
        String volumes = Shell.output("docker", "volume", "ls", "-q", "--filter",
            "label=com.docker.compose.project=" + project);
        for (String volume : volumes.lines().toList()) {
            Shell.output("docker", "volume", "rm", volume);
        }
        return exit;
    }

    private FileChannel openLock() throws IOException {
        Files.createDirectories(Checkout.stateDir());
        return FileChannel.open(Checkout.stateDir().resolve(key + ".lock"), StandardOpenOption.CREATE,
            StandardOpenOption.WRITE);
    }

    private static String hostname() {
        return Shell.output("uname", "-n");
    }
}
