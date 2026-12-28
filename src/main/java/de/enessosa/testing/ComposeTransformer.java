package de.enessosa.testing;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;

/**
 * Turns the resolved Compose config of a repository into a test system that cannot touch production.
 * Anything that cannot be separated safely is refused.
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
     * @param compose output of docker compose config, modified in place
     * @param env variables for the services in env_services
     * @param labels labels for all containers
     */
    public void apply(ObjectNode compose, int testPort, Map<String, String> env, Map<String, String> labels) {
        // let Compose assign new names, derived from the project <repo>-test
        compose.remove("name");
        for (String section : List.of("volumes", "networks", "secrets", "configs")) {
            for (Entry<String, JsonNode> entry : compose.path(section).properties()) {
                String what = section + "." + entry.getKey();
                if (entry.getValue().path("external").asBoolean()) {
                    throw refuse(what + " is external and does not belong to the test system");
                }
                if (section.equals("volumes") && !entry.getValue().path("driver_opts").isEmpty()) {
                    throw refuse(what + " uses driver_opts and may point to production data");
                }
                if (entry.getValue() instanceof ObjectNode node) {
                    node.remove("name");
                }
            }
        }

        JsonNode services = compose.path("services");
        if (!services.has(config.web().service())) {
            throw new UserError("Service '" + config.web().service() + "' (web.service) is missing in the Compose file");
        }
        for (String name : config.envServices()) {
            if (!services.has(name)) {
                throw new UserError("Service '" + name + "' (env_services) is missing in the Compose file");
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
                // double every $, otherwise Compose interpolates the value again
                env.forEach((key, value) -> target.put(key, value.replace("$", "$$")));
            }
            ObjectNode serviceLabels = service.withObjectProperty("labels");
            labels.forEach(serviceLabels::put);
        }
        if (!builds) {
            throw refuse("no service has 'build', so the code from the repository would not be used");
        }
    }

    private void checkIsolation(String name, ObjectNode service) {
        for (String key : HOST_NAMESPACES) {
            String value = service.path(key).asText("");
            if (value.equals("host") || value.startsWith("container:")) {
                throw refuse(name + " uses " + key + ": " + value);
            }
        }
        if (service.path("privileged").asBoolean() || !service.path("devices").isEmpty()) {
            throw refuse(name + " requires direct access to the host (privileged/devices)");
        }
        for (JsonNode from : service.path("volumes_from")) {
            if (from.asText().startsWith("container:")) {
                throw refuse(name + " uses volumes_from " + from.asText());
            }
        }
        for (JsonNode volume : service.path("volumes")) {
            if (volume.path("type").asText().equals("bind") && !insideCheckout(volume.path("source").asText())) {
                throw refuse(name + " mounts a path outside the checkout: "
                    + volume.path("source").asText());
            }
        }
    }

    private static void isolate(ObjectNode service) {
        service.remove("container_name");
        if (service.get("build") instanceof ObjectNode build) {
            // otherwise the test build overwrites a production image of the same name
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
            // resolve symlinks; Docker creates missing directories inside the checkout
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
        return new UserError("Cannot be separated safely from production: " + reason);
    }
}
