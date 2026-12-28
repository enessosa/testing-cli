package de.enessosa.testing;

import de.enessosa.testing.commands.LogsCommand;
import de.enessosa.testing.commands.OptidashCommand;
import de.enessosa.testing.commands.RefreshCommand;
import de.enessosa.testing.commands.ResetDbCommand;
import de.enessosa.testing.commands.StatusCommand;
import de.enessosa.testing.commands.StopCommand;
import de.enessosa.testing.commands.UpdateCommand;
import picocli.CommandLine;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;

@Command(name = "testing",
    versionProvider = Installation.class,
    description = "Isolated test systems for your GitHub repositories.",
    subcommands = {
        RefreshCommand.class,
        StatusCommand.class,
        LogsCommand.class,
        StopCommand.class,
        ResetDbCommand.class,
        OptidashCommand.class,
        UpdateCommand.class
    })
public final class TestingCli {

    @Option(names = {"-h", "--help"}, usageHelp = true, description = "Show this usage and exit")
    private boolean showHelp;

    @Option(names = {"-V", "--version"}, versionHelp = true, description = "Show the installed version and exit")
    private boolean showVersion;

    public static void main(String[] args) {
        System.exit(commandLine().execute(args));
    }

    static CommandLine commandLine() {
        CommandLine cli = new CommandLine(new TestingCli());
        // show the usage when no subcommand is given
        cli.setExecutionStrategy(result -> {
            if (!result.hasSubcommand() && !result.isUsageHelpRequested() && !result.isVersionHelpRequested()) {
                cli.usage(cli.getOut());
                return 0;
            }
            return new CommandLine.RunLast().execute(result);
        });
        cli.setExecutionExceptionHandler((e, cmd, result) -> {
            if (!(e instanceof UserError)) {
                throw e;
            }
            cmd.getErr().println("Error: " + e.getMessage());
            return 1;
        });
        return cli;
    }
}
