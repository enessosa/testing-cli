package de.enessosa.testing;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;

/**
 * Macht aus der aufgelösten Compose-Config eines Repos ein Testsystem, das Prod nicht berühren kann.
 * Was sich nicht sicher trennen lässt, wird abgelehnt.
 */
public final class ComposeTransformer {

    private static final List<String> HOST_NAMESPACES = List.of("network_mode", "pid", "ipc", "uts", "cgroup",
        "userns_mode");

    private final Path checkout;
    private final RepoConfig config;

    public ComposeTransformer(Path checkout, RepoConfig config) {
        this.checkout = checkout;
        this.config = config;
    }

    /**
     * @param compose Ausgabe von docker compose config, wird verändert
     * @param env Variablen für die Services aus env_services
     * @param labels Labels für alle Container
     */
    public void apply(ObjectNode compose, int testPort, Map<String, String> env, Map<String, String> labels) {
        // Namen neu vergeben lassen, sie hängen dann am Projekt <repo>-test
        compose.remove("name");
        for (String section : List.of("volumes", "networks", "secrets", "configs")) {
            for (Entry<String, JsonNode> entry : compose.path(section).properties()) {
                String what = section + "." + entry.getKey();
                if (entry.getValue().path("external").asBoolean()) {
                    throw refuse(what + " ist external und gehört nicht zum Testsystem");
                }
                if (section.equals("volumes") && !entry.getValue().path("driver_opts").isEmpty()) {
                    throw refuse(what + " nutzt driver_opts und kann auf Prod-Daten zeigen");
                }
                if (entry.getValue() instanceof ObjectNode node) {
                    node.remove("name");
                }
            }
        }

        JsonNode services = compose.path("services");
        if (!services.has(config.web().service())) {
            throw new UserError("Service '" + config.web().service() + "' (web.service) fehlt in der Compose-Datei");
        }
        for (String name : config.envServices()) {
            if (!services.has(name)) {
                throw new UserError("Service '" + name + "' (env_services) fehlt in der Compose-Datei");
            }
        }
        boolean builds = false;
        for (Entry<String, JsonNode> entry : services.properties()) {
            ObjectNode service = (ObjectNode) entry.getValue();
            builds |= service.has("build");
            checkIsolation(entry.getKey(), service);
            isolate(service);
            if (entry.getKey().equals(config.web().service())) {
                publish(service, testPort);
            } else {
                service.remove("ports");
            }
            if (config.envServices().contains(entry.getKey())) {
                ObjectNode target = service.withObjectProperty("environment");
                // $ verdoppeln, sonst ersetzt Compose im Wert noch einmal Variablen
                env.forEach((key, value) -> target.put(key, value.replace("$", "$$")));
            }
            ObjectNode serviceLabels = service.withObjectProperty("labels");
            labels.forEach(serviceLabels::put);
        }
        if (!builds) {
            throw refuse("kein Service hat 'build', es würde also nicht der Code aus dem Repo laufen");
        }
    }

    private void checkIsolation(String name, ObjectNode service) {
        for (String key : HOST_NAMESPACES) {
            String value = service.path(key).asText("");
            if (value.equals("host") || value.startsWith("container:")) {
                throw refuse(name + " nutzt " + key + ": " + value);
            }
        }
        if (service.path("privileged").asBoolean() || !service.path("devices").isEmpty()) {
            throw refuse(name + " will direkten Zugriff auf den Host (privileged/devices)");
        }
        for (JsonNode from : service.path("volumes_from")) {
            if (from.asText().startsWith("container:")) {
                throw refuse(name + " nutzt volumes_from " + from.asText());
            }
        }
        for (JsonNode volume : service.path("volumes")) {
            if (volume.path("type").asText().equals("bind") && !insideCheckout(volume.path("source").asText())) {
                throw refuse(name + " bindet einen Ordner außerhalb des Checkouts ein: "
                    + volume.path("source").asText());
            }
        }
    }

    private static void isolate(ObjectNode service) {
        service.remove("container_name");
        if (service.get("build") instanceof ObjectNode build) {
            // sonst überschreibt der Test-Build ein gleichnamiges Prod-Image
            service.remove("image");
            build.remove("tags");
        }
    }

    private void publish(ObjectNode service, int testPort) {
        String hostIp = null;
        for (JsonNode port : service.path("ports")) {
            if (port.path("target").asInt() == config.web().port() && port.hasNonNull("host_ip")) {
                hostIp = port.path("host_ip").asText();
            }
        }
        ObjectNode port = service.putArray("ports").addObject();
        port.put("mode", "ingress").put("protocol", "tcp");
        port.put("target", config.web().port()).put("published", String.valueOf(testPort));
        if (hostIp != null) {
            port.put("host_ip", hostIp);
        }
    }

    private boolean insideCheckout(String source) {
        Path path = Path.of(source).normalize();
        try {
            // Symlinks auflösen; noch nicht vorhandene Ordner legt Docker im Checkout an
            Path existing = path;
            while (!existing.toFile().exists() && existing.getParent() != null) {
                existing = existing.getParent();
            }
            return path.startsWith(checkout.normalize())
                && existing.toRealPath().startsWith(checkout.toRealPath());
        } catch (IOException e) {
            return false;
        }
    }

    private static UserError refuse(String reason) {
        return new UserError("Nicht sicher von Prod trennbar: " + reason);
    }
}
