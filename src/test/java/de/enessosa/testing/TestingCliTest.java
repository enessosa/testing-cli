package de.enessosa.testing;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.PrintWriter;
import java.io.StringWriter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import picocli.CommandLine;

class TestingCliTest {

    private final StringWriter err = new StringWriter();
    private final CommandLine cli = TestingCli.commandLine().setErr(new PrintWriter(err, true));

    @ParameterizedTest
    @ValueSource(strings = {"refresh x -b y -f", "refresh x --branch=y --force-creation", "refresh -b y x",
        "logs x", "logs x backend", "stop x", "reset-db x", "status",
        "update", "update -b x"})
    void acceptsShortAndLongOptions(String args) {
        cli.parseArgs(args.split(" "));
    }

    @Test
    void missingRepoIsUsageError() {
        assertThat(cli.execute("refresh")).isEqualTo(2);
    }

    @Test
    void warnsWhenRepoHasNoConfig() {
        assertThat(cli.execute("refresh", "does-not-exist-for-sure")).isEqualTo(1);
        assertThat(err.toString()).contains("Warning", "--force-creation");
    }
}
