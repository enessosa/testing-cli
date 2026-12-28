package de.enessosa.testing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DefaultConfigTest {

    @TempDir
    Path checkout;

    @TempDir
    Path out;

    private RepoConfig create(DefaultConfig.Prod prod) throws IOException {
        String yaml = DefaultConfig.render("enessosa/x", "main", checkout, prod);
        return RepoConfig.load(Files.writeString(out.resolve("x.yaml"), yaml));
    }

    @Test
    void usesComposeFileThatBuilds() throws IOException {
        Files.writeString(Files.createDirectory(checkout.resolve("deploy")).resolve("compose.yaml"),
            "services: {web: {image: x, ports: ['1:1']}}");
        Files.writeString(checkout.resolve("docker-compose.yml"), """
            services:
              db: {image: postgres, ports: ["5432:5432"]}
              backend: {build: ./backend}
              frontend: {build: ./frontend, ports: ["${APP_PORT:-8590}:80"]}
            """);

        RepoConfig config = create(new DefaultConfig.Prod(null, null));

        assertThat(config.compose()).isEqualTo("docker-compose.yml");
        assertThat(config.web()).isEqualTo(new RepoConfig.Web("frontend", 80));
        assertThat(config.prodPort()).isEqualTo(8590);
        assertThat(config.envServices()).containsExactly("backend");
    }

    @Test
    void fallsBackToDockerfileAndNeverAllowsProdVariables() throws IOException {
        Files.writeString(checkout.resolve("Dockerfile"), "FROM node\nVOLUME /data\nEXPOSE 3000\n");
        Path env = Files.writeString(out.resolve(".env"), "SMTP_PASSWORD=secret\n");

        RepoConfig config = create(new DefaultConfig.Prod(env, 8610));

        assertThat(config.testPort(EnvFile.read(env))).isEqualTo(8611);
        assertThat(config.envAllow()).isEmpty();
        assertThat(TestSystem.inlineCompose(config.services()).at("/volumes").has("data")).isTrue();
        assertThat(Files.readString(out.resolve("x.yaml"))).contains("SMTP_PASSWORD").doesNotContain("secret");
    }

    @Test
    void failsWithoutAnythingToBuild() {
        assertThatThrownBy(() -> create(new DefaultConfig.Prod(null, null))).isInstanceOf(UserError.class);
    }
}
