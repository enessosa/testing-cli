package de.enessosa.testing;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import picocli.CommandLine.IVersionProvider;

/** The installed CLI itself: version and update from GitHub. */
public final class Installation implements IVersionProvider {

    private static final String REPO = "enessosa/testing-cli";

    @Override
    public String[] getVersion() {
        return new String[] {"testing " + installedCommit()};
    }

    /** Commit recorded by install.sh, with "-dirty" for local changes. */
    static String installedCommit() {
        try {
            return Files.readString(Checkout.stateDir().resolve("app").resolve("commit")).strip();
        } catch (IOException e) {
            return "unknown";
        }
    }

    /** Builds, tests and installs the version on GitHub. If the build fails, the old version stays in place. */
    public static void update(String branch) {
        Checkout checkout = Checkout.fetch("testing-cli", REPO, branch);
        String before = installedCommit();
        String commit = checkout.commit();
        if (commit.equals(before)) {
            System.out.println("Already up to date: " + checkout.describe());
            return;
        }
        Path script = checkout.dir().resolve("install.sh");
        if (!Files.isRegularFile(script)) {
            throw new UserError("There is no CLI on branch '" + branch + "'");
        }
        System.out.println("Updating to " + branch + ": " + checkout.describe());
        if (!Shell.start(List.of(script.toString()), checkout.dir(), null, null, false, true).ok()) {
            throw new UserError("Update failed, see the output above. Previously installed: " + before);
        }
        System.out.println("Updated: " + before + " -> " + commit);
    }
}
