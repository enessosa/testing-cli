package de.enessosa.testing.commands;

import de.enessosa.testing.ConfigStore;
import de.enessosa.testing.TestSystem;
import java.util.concurrent.Callable;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;

@Command(name = "stop", description = "Stop a test system and keep its data.")
public class StopCommand implements Callable<Integer> {

    @Option(names = {"-h", "--help"}, usageHelp = true, description = "Show this usage and exit")
    private boolean showHelp;

    @Parameters(paramLabel = "REPO", description = "Name of the repository")
    private String repo;

    @Override
    public Integer call() {
        String key = ConfigStore.key(repo);
        ConfigStore.standard().require(key);
        return new TestSystem(key).run("down");
    }
}
