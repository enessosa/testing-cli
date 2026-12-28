package de.enessosa.testing;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import picocli.CommandLine.IVersionProvider;

/** Das installierte CLI selbst: Version und Update von GitHub. */
public final class Installation implements IVersionProvider {

    private static final String REPO = "enessosa/testing-cli";

    @Override
    public String[] getVersion() {
        return new String[] {"testing " + installedCommit()};
    }

    /** Von install.sh hinterlegter Commit, mit "-dirty" bei lokalen Änderungen. */
    static String installedCommit() {
        try {
            return Files.readString(Checkout.stateDir().resolve("app").resolve("commit")).strip();
        } catch (IOException e) {
            return "unbekannt";
        }
    }

    /** Baut, testet und installiert den Stand von GitHub. Schlägt der Build fehl, bleibt die alte Version. */
    public static void update(String branch) {
        Checkout checkout = Checkout.fetch("testing-cli", REPO, branch);
        String before = installedCommit();
        String commit = checkout.commit();
        if (commit.equals(before)) {
            System.out.println("Schon aktuell: " + checkout.describe());
            return;
        }
        Path script = checkout.dir().resolve("install.sh");
        if (!Files.isRegularFile(script)) {
            throw new UserError("Auf '" + branch + "' liegt noch kein CLI. Ist der PR schon gemergt?");
        }
        System.out.println("Aktualisiere auf " + branch + ": " + checkout.describe());
        if (!Shell.start(List.of(script.toString()), checkout.dir(), null, null, false, true).ok()) {
            throw new UserError("Update fehlgeschlagen, siehe Ausgabe oben. Installiert war " + before);
        }
        System.out.println("Aktualisiert: " + before + " -> " + commit);
    }
}
