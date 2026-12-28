package de.enessosa.testing;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.TreeSet;
import java.util.stream.Stream;

/** Findet Configs: eigene in ~/.config/testing haben Vorrang vor den mitgelieferten. */
public class ConfigStore {

    private final Path userDir;
    private final Path shippedDir;

    public ConfigStore(Path userDir, Path shippedDir) {
        this.userDir = userDir;
        this.shippedDir = shippedDir;
    }

    public static ConfigStore standard() {
        String shipped = System.getenv("TESTING_REPOS");
        return new ConfigStore(Path.of(System.getProperty("user.home"), ".config", "testing"),
            Path.of(shipped == null ? "repos" : shipped));
    }

    /** Kleingeschriebener Name, unter dem Config, Checkout und Compose-Projekt laufen. */
    public static String key(String repo) {
        if (!repo.matches("[A-Za-z0-9][A-Za-z0-9._-]*")) {
            throw new UserError("Ungültiger Repo-Name '" + repo + "', erwartet wird nur der Name, z. B. mediasystem");
        }
        return repo.toLowerCase(Locale.ROOT);
    }

    public Optional<Path> find(String key) {
        return Stream.of(userDir, shippedDir).map(dir -> dir.resolve(key + ".yaml")).filter(Files::isRegularFile)
            .findFirst();
    }

    public RepoConfig require(String key) {
        Path file = find(key).orElseThrow(() -> new UserError("'" + key + "' hat noch keine Config. "
            + "Anlegen mit: testing refresh " + key + " --force-creation"));
        return RepoConfig.load(file);
    }

    public Path userFile(String key) {
        return userDir.resolve(key + ".yaml");
    }

    public List<String> keys() {
        TreeSet<String> keys = new TreeSet<>();
        for (Path dir : List.of(userDir, shippedDir)) {
            if (!Files.isDirectory(dir)) {
                continue;
            }
            try (Stream<Path> files = Files.list(dir)) {
                files.map(f -> f.getFileName().toString()).filter(n -> n.endsWith(".yaml"))
                    .forEach(n -> keys.add(n.substring(0, n.length() - ".yaml".length())));
            } catch (IOException e) {
                throw new UserError("Configs in " + dir + " nicht lesbar: " + e.getMessage());
            }
        }
        return List.copyOf(keys);
    }
}
