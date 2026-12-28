package de.enessosa.testing.commands;

import de.enessosa.testing.ConfigStore;
import de.enessosa.testing.Shell;
import java.io.PrintWriter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import picocli.CommandLine.Command;
import picocli.CommandLine.Model.CommandSpec;
import picocli.CommandLine.Option;
import picocli.CommandLine.Spec;

@Command(name = "status", description = "Alle Testsysteme anzeigen.")
public class StatusCommand implements Runnable {

    @Option(names = {"-h", "--help"}, usageHelp = true, description = "Diese Hilfe anzeigen")
    private boolean showHelp;

    private static final String ROW = "%-20s %-30s %-9s %-6s %s%n";

    @Spec
    private CommandSpec spec;

    @Override
    public void run() {
        Map<String, List<String[]>> containers = new LinkedHashMap<>();
        ConfigStore.standard().keys().forEach(key -> containers.put(key, new ArrayList<>()));
        String output = Shell.output("docker", "ps", "-a", "--filter", "label=testing.repo", "--format",
            "{{.Label \"testing.repo\"}}\t{{.Label \"testing.branch\"}}\t{{.Label \"testing.commit\"}}\t"
                + "{{.Label \"testing.port\"}}\t{{.State}}");
        output.lines().map(line -> line.split("\t", -1))
            .forEach(c -> containers.computeIfAbsent(c[0], key -> new ArrayList<>()).add(c));

        PrintWriter out = spec.commandLine().getOut();
        out.printf(ROW, "REPO", "BRANCH", "COMMIT", "PORT", "CONTAINER");
        containers.forEach((key, list) -> {
            if (list.isEmpty()) {
                out.printf(ROW, key, "-", "-", "-", "gestoppt");
                return;
            }
            String[] first = list.getFirst();
            long running = list.stream().filter(c -> c[4].equals("running")).count();
            out.printf(ROW, key, first[1], first[2], first[3], running + "/" + list.size() + " laufen");
        });
        out.flush();
    }
}
