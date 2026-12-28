package de.enessosa.testing;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * Config of a repository.
 *
 * @param compose Compose file in the repository, alternative to {@code services}
 * @param services Compose services defined in the config, for repositories without a suitable Compose file
 * @param web service and container port to publish
 * @param prodPort port of the production system, the test system gets the next one
 * @param prodPortVar optional variable from the production .env that overrides prodPort
 * @param envServices services that receive the variables from envAllow and envOverride
 * @param envAllow variables to take from the production .env, all others are left out
 */
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record RepoConfig(
    String repo,
    String branch,
    String compose,
    JsonNode services,
    Web web,
    int prodPort,
    String prodPortVar,
    Path prodEnv,
    List<String> envServices,
    List<String> envAllow,
    Map<String, String> envOverride,
    Health health) {

    static final ObjectMapper YAML = new ObjectMapper(new YAMLFactory());

    public record Web(String service, int port) { }

    /** @param status expected HTTP status codes, empty = anything below 500 */
    public record Health(String path, List<Integer> status) {
        public Health {
            path = path == null ? "/" : path;
            status = status == null ? List.of() : List.copyOf(status);
        }

        boolean accepts(int code) {
            return status.isEmpty() ? code > 0 && code < 500 : status.contains(code);
        }
    }

    public RepoConfig {
        branch = branch == null ? "main" : branch;
        envServices = envServices == null ? List.of() : List.copyOf(envServices);
        envAllow = envAllow == null ? List.of() : List.copyOf(envAllow);
        envOverride = envOverride == null ? Map.of() : Map.copyOf(envOverride);
        health = health == null ? new Health(null, null) : health;
    }

    public static RepoConfig load(Path file) {
        RepoConfig config;
        try {
            config = YAML.readValue(file.toFile(), RepoConfig.class);
        } catch (IOException e) {
            throw new UserError("Config " + file + " is invalid: " + e.getMessage());
        }
        if (config.repo == null || config.web == null || config.web.service() == null || config.web.port() <= 0
            || config.prodPort <= 0) {
            throw new UserError("Config " + file + " needs at least repo, web.service, web.port and prod_port");
        }
        if ((config.compose == null) == (config.services == null)) {
            throw new UserError("Config " + file + " needs exactly one of compose or services");
        }
        if (!config.envAllow.isEmpty() && config.prodEnv == null) {
            throw new UserError("Config " + file + ": env_allow requires prod_env");
        }
        return config;
    }

    /** Production port + 1. */
    public int testPort(Map<String, String> prodVars) {
        String value = prodPortVar == null ? null : prodVars.get(prodPortVar);
        if (value == null || value.isBlank()) {
            return prodPort + 1;
        }
        try {
            return Integer.parseInt(value.trim()) + 1;
        } catch (NumberFormatException e) {
            throw new UserError(prodPortVar + " in " + prodEnv + " is not a port number");
        }
    }
}
