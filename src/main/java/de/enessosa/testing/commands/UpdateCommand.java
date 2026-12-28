package de.enessosa.testing.commands;

import de.enessosa.testing.Installation;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;

@Command(name = "update", description = "Dieses CLI auf den Stand von GitHub aktualisieren.")
public class UpdateCommand implements Runnable {

    @Option(names = {"-h", "--help"}, usageHelp = true, description = "Diese Hilfe anzeigen")
    private boolean showHelp;

    @Option(names = {"-b", "--branch"}, paramLabel = "BRANCH", defaultValue = "main",
        description = "Branch von testing-cli (Standard: ${DEFAULT-VALUE})")
    private String branch;

    @Override
    public void run() {
        Installation.update(branch);
    }
}
