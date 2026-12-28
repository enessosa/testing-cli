package de.enessosa.testing.commands;

import de.enessosa.testing.ConfigStore;
import de.enessosa.testing.DefaultConfig;
import de.enessosa.testing.RepoConfig;
import de.enessosa.testing.TestSystem;
import java.nio.file.Path;
import java.util.concurrent.Callable;
import picocli.CommandLine.Command;
import picocli.CommandLine.Model.CommandSpec;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;
import picocli.CommandLine.Spec;

@Command(name = "refresh", description = "Fetch a repository from GitHub, build and start it.")
public class RefreshCommand implements Callable<Integer> {

    @Option(names = {"-h", "--help"}, usageHelp = true, description = "Show this usage and exit")
    private boolean showHelp;

    @Spec
    private CommandSpec spec;

    @Parameters(paramLabel = "REPO", description = "Name of the GitHub repository, e.g. mediasystem")
    private String repo;

    @Option(names = {"-b", "--branch"}, paramLabel = "BRANCH",
        description = "Branch on GitHub (default: branch from the config)")
    private String branch;

    @Option(names = {"-f", "--force-creation"},
        description = "Create a default config if the repository has none. Does not start anything.")
    private boolean forceCreation;

    @Override
    public Integer call() {
        ConfigStore store = ConfigStore.standard();
        String key = ConfigStore.key(repo);
        if (store.find(key).isEmpty()) {
            return forceCreation ? create(store, key) : warn(key);
        }
        if (forceCreation) {
            spec.commandLine().getOut().println("Config already exists and is left unchanged: "
                + store.find(key).get());
        }
        RepoConfig config = store.require(key);
        new TestSystem(key).refresh(config, branch == null ? config.branch() : branch);
        return 0;
    }

    private int warn(String key) {
        spec.commandLine().getErr().println("Warning: '" + key + "' has no config yet, nothing was started."
            + System.lineSeparator() + "Create a default config: testing refresh " + key + " --force-creation");
        return 1;
    }

    private int create(ConfigStore store, String key) {
        Path file = store.userFile(key);
        String yaml = DefaultConfig.create(key, file);
        spec.commandLine().getOut().println("Created default config: " + file + System.lineSeparator()
            + System.lineSeparator() + yaml + System.lineSeparator()
            + "Please review it, then start with: testing refresh " + key);
        return 0;
    }
}
