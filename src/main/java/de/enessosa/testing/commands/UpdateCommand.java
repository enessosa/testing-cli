package de.enessosa.testing.commands;

import de.enessosa.testing.Installation;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;

@Command(name = "update", description = "Update this CLI from GitHub.")
public class UpdateCommand implements Runnable {

    @Option(names = {"-h", "--help"}, usageHelp = true, description = "Show this usage and exit")
    private boolean showHelp;

    @Option(names = {"-b", "--branch"}, paramLabel = "BRANCH", defaultValue = "main",
        description = "Branch of testing-cli (default: ${DEFAULT-VALUE})")
    private String branch;

    @Override
    public void run() {
        Installation.update(branch);
    }
}
