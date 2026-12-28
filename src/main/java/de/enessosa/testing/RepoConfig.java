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
 * Config eines Repos.
 *
 * @param compose Compose-Datei im Repo, alternativ {@code services}
 * @param services Compose-Services direkt in der Config, für Repos ohne passende Compose-Datei
 * @param web Service und Container-Port, der erreichbar sein soll
 * @param prodPort Port des Prod-Systems, das Testsystem bekommt den nächsten
 * @param prodPortVar optionale Variable aus der Prod-.env, die prodPort überschreibt
 * @param envServices Services, die die Variablen aus envAllow und envOverride bekommen
 * @param envAllow Variablen, die aus der Prod-.env übernommen werden, alle anderen bleiben draußen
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

    /** @param status erwartete HTTP-Codes, leer = alles unter 500 */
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
            throw new UserError("Config " + file + " ist ungültig: " + e.getMessage());
        }
        if (config.repo == null || config.web == null || config.web.service() == null || config.web.port() <= 0
            || config.prodPort <= 0) {
            throw new UserError("Config " + file + " braucht mindestens repo, web.service, web.port und prod_port");
        }
        if ((config.compose == null) == (config.services == null)) {
            throw new UserError("Config " + file + " braucht genau eins von compose oder services");
        }
        if (!config.envAllow.isEmpty() && config.prodEnv == null) {
            throw new UserError("Config " + file + ": env_allow braucht prod_env");
        }
        return config;
    }

    /** Prod-Port + 1. */
    public int testPort(Map<String, String> prodVars) {
        String value = prodPortVar == null ? null : prodVars.get(prodPortVar);
        if (value == null || value.isBlank()) {
            return prodPort + 1;
        }
        try {
            return Integer.parseInt(value.trim()) + 1;
        } catch (NumberFormatException e) {
            throw new UserError(prodPortVar + " in " + prodEnv + " ist keine Portnummer");
        }
    }
}
