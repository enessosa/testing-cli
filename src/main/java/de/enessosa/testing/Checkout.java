package de.enessosa.testing;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Separate checkout per repository, always fetched from GitHub. Local project folders are never used. */
public record Checkout(Path dir) {

    public static Checkout fetch(String key, String repo, String branch) {
        Path dir = stateDir().resolve("src").resolve(key);
        String path = dir.toString();
        if (!Files.isDirectory(dir.resolve(".git"))) {
            try {
                Files.createDirectories(dir.getParent());
            } catch (IOException e) {
                throw new UserError("Cannot create directory: " + dir.getParent());
            }
            Shell.output("git", "clone", "-q", "https://github.com/" + repo + ".git", path);
        }
        if (!Shell.capture(true, "git", "-C", path, "fetch", "-q", "origin", "refs/heads/" + branch).ok()) {
            throw new UserError("Could not fetch branch '" + branch + "' from GitHub");
        }
        Shell.output("git", "-C", path, "checkout", "-q", "--force", "--detach", "FETCH_HEAD");
        return new Checkout(dir);
    }

    public String commit() {
        return Shell.output("git", "-C", dir.toString(), "rev-parse", "HEAD").substring(0, 12);
    }

    public String describe() {
        return Shell.output("git", "-C", dir.toString(), "log", "-1", "--format=%h %s");
    }

    public static Path stateDir() {
        return Path.of(System.getProperty("user.home"), ".local", "share", "testing");
    }
}
