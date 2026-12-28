package de.enessosa.testing.commands;

import de.enessosa.testing.ConfigStore;
import de.enessosa.testing.TestSystem;
import de.enessosa.testing.UserError;
import java.util.Scanner;
import java.util.concurrent.Callable;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;

@Command(name = "reset-db", description = "Testsystem stoppen und alle Test-Daten löschen (Datenbank und andere Volumes).")
public class ResetDbCommand implements Callable<Integer> {

    @Option(names = {"-h", "--help"}, usageHelp = true, description = "Diese Hilfe anzeigen")
    private boolean showHelp;

    @Parameters(paramLabel = "REPO", description = "Name des Repos")
    private String repo;

    @Override
    public Integer call() {
        String key = ConfigStore.key(repo);
        ConfigStore.standard().require(key);
        System.out.print("Test-Daten von " + key + " wirklich löschen? [j/N] ");
        System.out.flush();
        Scanner in = new Scanner(System.in);
        if (!in.hasNextLine() || !in.nextLine().strip().equalsIgnoreCase("j")) {
            throw new UserError("abgebrochen");
        }
        int exit = new TestSystem(key).deleteData();
        System.out.println("Gelöscht. Neu starten mit: testing refresh " + key);
        return exit;
    }
}
