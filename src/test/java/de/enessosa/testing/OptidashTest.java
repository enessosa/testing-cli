package de.enessosa.testing;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class OptidashTest {

    @TempDir
    private Path temp;

    @Test
    void combinesContainersPerRepository() {
        assertThat(DeployedSystem.parse("b\tmain\tabc\t8581\trunning\nb\tmain\tabc\t8581\texited\na\tx\tdef\t91\trunning"))
            .containsExactly(new DeployedSystem("a", "x", "def", "91", 1, 1),
                new DeployedSystem("b", "main", "abc", "8581", 1, 2));
        assertThat(DeployedSystem.parse("")).isEmpty();
    }

    @Test
    void canBeTurnedOnAndOff() throws IOException {
        Path dir = temp.resolve("optidash");
        Optidash optidash = new Optidash(dir);
        assertThat(optidash.enabled()).isFalse();
        optidash.disable();

        optidash.enable(List.of(new DeployedSystem("a", "main", "abc", "8581", 1, 1)));
        assertThat(optidash.enabled()).isTrue();
        JsonNode system = new ObjectMapper().readTree(dir.resolve("systems.json").toFile()).path("systems").path(0);
        assertThat(system.path("repo").asText()).isEqualTo("a");
        assertThat(system.path("port").isInt()).isTrue();

        optidash.disable();
        assertThat(optidash.enabled()).isFalse();
        assertThat(Files.isDirectory(dir)).isTrue();
    }

    @Test
    void syncDoesNothingWhileOff() {
        new Optidash(temp.resolve("optidash")).sync();
        assertThat(temp.resolve("optidash")).doesNotExist();
    }
}
