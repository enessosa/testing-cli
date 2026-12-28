package de.enessosa.testing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class RepoConfigTest {

    @TempDir
    Path dir;

    private RepoConfig load(String yaml) throws IOException {
        return RepoConfig.load(Files.writeString(dir.resolve("x.yaml"), yaml));
    }

    @Test
    void shippedConfigsAreValid() {
        ConfigStore store = new ConfigStore(dir, Path.of("repos"));
        assertThat(store.keys()).containsExactly("fintrace", "mediasystem");
        store.keys().forEach(store::require);
    }

    @Test
    void userConfigWinsOverShipped() throws IOException {
        Files.writeString(dir.resolve("fintrace.yaml"), "");
        assertThat(new ConfigStore(dir, Path.of("repos")).find("fintrace")).contains(dir.resolve("fintrace.yaml"));
    }

    @Test
    void testPortIsProdPortPlusOne() {
        RepoConfig config = new ConfigStore(dir, Path.of("repos")).require("mediasystem");
        assertThat(config.testPort(Map.of())).isEqualTo(8581);
        assertThat(config.testPort(Map.of("APP_PORT", "9000"))).isEqualTo(9001);
    }

    @Test
    void onlyAllowedProdVariablesAreUsed() {
        RepoConfig config = new RepoConfig("a/b", null, "c", null, new RepoConfig.Web("w", 1), 1, null,
            Path.of("/x"), null, List.of("KEY", "MISSING"), Map.of("MODE", "test"), null);
        assertThat(TestSystem.selectEnv(config, Map.of("KEY", "1", "SMTP_PASSWORD", "2", "MODE", "prod")))
            .containsOnly(Map.entry("KEY", "1"), Map.entry("MODE", "test"));
    }

    @Test
    void rejectsTyposAndMissingFields() {
        assertThatThrownBy(() -> load("repo: a/b\nenv_alow: [X]\n")).isInstanceOf(UserError.class);
        assertThatThrownBy(() -> load("repo: a/b\n")).isInstanceOf(UserError.class);
    }

    @Test
    void rejectsPathsAsRepoName() {
        assertThat(ConfigStore.key("MediaSystem")).isEqualTo("mediasystem");
        assertThatThrownBy(() -> ConfigStore.key("../x")).isInstanceOf(UserError.class);
        assertThatThrownBy(() -> ConfigStore.key("other/repo")).isInstanceOf(UserError.class);
    }
}
