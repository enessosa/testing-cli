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

@Command(name = "refresh", description = "Stand von GitHub holen, bauen und starten.")
public class RefreshCommand implements Callable<Integer> {

    @Option(names = {"-h", "--help"}, usageHelp = true, description = "Diese Hilfe anzeigen")
    private boolean showHelp;

    @Spec
    private CommandSpec spec;

    @Parameters(paramLabel = "REPO", description = "Name des GitHub-Repos, z. B. mediasystem")
    private String repo;

    @Option(names = {"-b", "--branch"}, paramLabel = "BRANCH",
        description = "Branch auf GitHub (Standard: branch aus der Config)")
    private String branch;

    @Option(names = {"-f", "--force-creation"},
        description = "Default-Config anlegen, falls das Repo noch keine hat. Startet noch nichts.")
    private boolean forceCreation;

    @Override
    public Integer call() {
        ConfigStore store = ConfigStore.standard();
        String key = ConfigStore.key(repo);
        if (store.find(key).isEmpty()) {
            return forceCreation ? create(store, key) : warn(key);
        }
        if (forceCreation) {
            spec.commandLine().getOut().println("Config existiert schon und bleibt unverändert: "
                + store.find(key).get());
        }
        RepoConfig config = store.require(key);
        new TestSystem(key).refresh(config, branch == null ? config.branch() : branch);
        return 0;
    }

    private int warn(String key) {
        spec.commandLine().getErr().println("Warnung: '" + key + "' hat noch keine Config, es wurde nichts gestartet."
            + System.lineSeparator() + "Default-Config anlegen: testing refresh " + key + " --force-creation");
        return 1;
    }

    private int create(ConfigStore store, String key) {
        Path file = store.userFile(key);
        String yaml = DefaultConfig.create(key, file);
        spec.commandLine().getOut().println("Default-Config angelegt: " + file + System.lineSeparator()
            + System.lineSeparator() + yaml + System.lineSeparator()
            + "Bitte prüfen, dann starten mit: testing refresh " + key);
        return 0;
    }
}
