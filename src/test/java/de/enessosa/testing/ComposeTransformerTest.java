package de.enessosa.testing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ComposeTransformerTest {

    @TempDir
    Path checkout;

    private JsonNode transform(String yaml, Map<String, String> env) throws IOException {
        RepoConfig config = new RepoConfig("enessosa/x", null, "compose.yaml", null, new RepoConfig.Web("web", 80),
            8000, null, null, List.of("web"), null, null, null);
        ObjectNode compose = (ObjectNode) RepoConfig.YAML.readTree(yaml.replace("CHECKOUT", checkout.toString()));
        new ComposeTransformer(checkout, config).apply(compose, 8001, env, Map.of("testing.repo", "x"));
        return compose;
    }

    private JsonNode web(String extra) throws IOException {
        return transform("services: {web: {build: {context: .}, " + extra + "}}", Map.of()).at("/services/web");
    }

    @Test
    void removesNamesThatCollideWithProd() throws IOException {
        JsonNode compose = transform("""
            name: prod
            services:
              web: {build: {context: ., tags: [app:prod]}, image: app:local, container_name: app}
            volumes: {data: {name: prod_data}}
            networks: {default: {name: prod_default}}
            """, Map.of());

        assertThat(compose.has("name")).isFalse();
        assertThat(compose.at("/services/web").has("container_name")).isFalse();
        assertThat(compose.at("/services/web").has("image")).isFalse();
        assertThat(compose.at("/services/web/build").has("tags")).isFalse();
        assertThat(compose.at("/volumes/data").has("name")).isFalse();
        assertThat(compose.at("/networks/default").has("name")).isFalse();
    }

    @Test
    void publishesOnlyTheWebPort() throws IOException {
        JsonNode compose = transform("""
            services:
              web:
                build: {context: .}
                ports: [{target: 80, published: "8000", host_ip: 127.0.0.1}, {target: 9000, published: "9000"}]
              db: {image: postgres, ports: [{target: 5432, published: "5432"}]}
            """, Map.of());

        JsonNode ports = compose.at("/services/web/ports");
        assertThat(ports).hasSize(1);
        assertThat(ports.at("/0/published").asText()).isEqualTo("8001");
        assertThat(ports.at("/0/target").asInt()).isEqualTo(80);
        assertThat(ports.at("/0/host_ip").asText()).isEqualTo("127.0.0.1");
        assertThat(compose.at("/services/db").has("ports")).isFalse();
        assertThat(compose.at("/services/db/image").asText()).isEqualTo("postgres");
    }

    @Test
    void injectsEnvOnlyIntoConfiguredServices() throws IOException {
        JsonNode compose = transform("services: {web: {build: {context: .}}, db: {image: postgres}}",
            Map.of("KEY", "a$b"));

        assertThat(compose.at("/services/web/environment/KEY").asText()).isEqualTo("a$$b");
        assertThat(compose.at("/services/db").has("environment")).isFalse();
        assertThat(compose.at("/services/db/labels/testing.repo").asText()).isEqualTo("x");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "network_mode: host",
        "network_mode: 'container:prod'",
        "pid: host",
        "privileged: true",
        "devices: [{source: /dev/sda}]",
        "volumes_from: ['container:prod']",
        "volumes: [{type: bind, source: /srv/app/data, target: /data}]",
        "volumes: [{type: bind, source: /var/run/docker.sock, target: /var/run/docker.sock}]",
        "volumes: [{type: bind, source: CHECKOUT/../other, target: /data}]"
    })
    void refusesAccessToHostOrProd(String setting) {
        assertThatThrownBy(() -> web(setting)).isInstanceOf(UserError.class).hasMessageContaining("Cannot be separated safely");
    }

    @Test
    void refusesSymlinkOutOfCheckout() throws IOException {
        Files.createSymbolicLink(checkout.resolve("link"), Path.of("/usr"));
        assertThatThrownBy(() -> web("volumes: [{type: bind, source: CHECKOUT/link, target: /data}]"))
            .isInstanceOf(UserError.class);
    }

    @Test
    void allowsBindInsideCheckout() {
        assertThatCode(() -> web("volumes: [{type: bind, source: CHECKOUT/public, target: /data}]"))
            .doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "volumes: {data: {external: true}}",
        "volumes: {data: {driver_opts: {device: /srv/app, o: bind}}}",
        "networks: {default: {external: true}}"
    })
    void refusesSharedResources(String section) {
        assertThatThrownBy(() -> transform("services: {web: {build: {context: .}}}\n" + section, Map.of()))
            .isInstanceOf(UserError.class).hasMessageContaining("Cannot be separated safely");
    }

    @Test
    void refusesComposeWithoutBuild() {
        assertThatThrownBy(() -> transform("services: {web: {image: app}}", Map.of()))
            .isInstanceOf(UserError.class).hasMessageContaining("build");
    }
}
