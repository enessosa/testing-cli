package de.enessosa.testing.commands;

import de.enessosa.testing.ConfigStore;
import de.enessosa.testing.TestSystem;
import java.util.concurrent.Callable;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;

@Command(name = "logs", description = "Follow the logs of a test system.")
public class LogsCommand implements Callable<Integer> {

    @Option(names = {"-h", "--help"}, usageHelp = true, description = "Show this usage and exit")
    private boolean showHelp;

    @Parameters(index = "0", paramLabel = "REPO", description = "Name of the repository")
    private String repo;

    @Parameters(index = "1", arity = "0..1", paramLabel = "SERVICE", description = "e.g. backend (default: all services)")
    private String service;

    @Override
    public Integer call() {
        String key = ConfigStore.key(repo);
        ConfigStore.standard().require(key);
        TestSystem system = new TestSystem(key);
        return service == null ? system.run("logs", "-f", "--tail", "100")
            : system.run("logs", "-f", "--tail", "100", service);
    }
}
