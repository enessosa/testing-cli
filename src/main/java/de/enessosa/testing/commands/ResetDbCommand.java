package de.enessosa.testing.commands;

import de.enessosa.testing.ConfigStore;
import de.enessosa.testing.TestSystem;
import de.enessosa.testing.UserError;
import java.util.Scanner;
import java.util.concurrent.Callable;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;

@Command(name = "reset-db", description = "Stop a test system and delete all its data (database and other volumes).")
public class ResetDbCommand implements Callable<Integer> {

    @Option(names = {"-h", "--help"}, usageHelp = true, description = "Show this usage and exit")
    private boolean showHelp;

    @Parameters(paramLabel = "REPO", description = "Name of the repository")
    private String repo;

    @Override
    public Integer call() {
        String key = ConfigStore.key(repo);
        ConfigStore.standard().require(key);
        System.out.print("Really delete the test data of " + key + "? [y/N] ");
        System.out.flush();
        Scanner in = new Scanner(System.in);
        if (!in.hasNextLine() || !in.nextLine().strip().equalsIgnoreCase("y")) {
            throw new UserError("aborted");
        }
        int exit = new TestSystem(key).deleteData();
        System.out.println("Deleted. Start again with: testing refresh " + key);
        return exit;
    }
}
