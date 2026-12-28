package de.enessosa.testing.commands;

import de.enessosa.testing.ConfigStore;
import de.enessosa.testing.DeployedSystem;
import java.io.PrintWriter;
import java.util.LinkedHashMap;
import java.util.Map;
import picocli.CommandLine.Command;
import picocli.CommandLine.Model.CommandSpec;
import picocli.CommandLine.Option;
import picocli.CommandLine.Spec;

@Command(name = "status", description = "List all test systems.")
public class StatusCommand implements Runnable {

    @Option(names = {"-h", "--help"}, usageHelp = true, description = "Show this usage and exit")
    private boolean showHelp;

    private static final String ROW = "%-20s %-30s %-9s %-6s %s%n";

    @Spec
    private CommandSpec spec;

    @Override
    public void run() {
        Map<String, DeployedSystem> systems = new LinkedHashMap<>();
        ConfigStore.standard().keys().forEach(key -> systems.put(key, null));
        DeployedSystem.list().forEach(system -> systems.put(system.repo(), system));

        PrintWriter out = spec.commandLine().getOut();
        out.printf(ROW, "REPO", "BRANCH", "COMMIT", "PORT", "CONTAINER");
        systems.forEach((key, system) -> {
            if (system == null) {
                out.printf(ROW, key, "-", "-", "-", "stopped");
                return;
            }
            out.printf(ROW, key, system.branch(), system.commit(), system.port(),
                system.running() + "/" + system.containers() + " running");
        });
        out.flush();
    }
}
