package de.enessosa.testing;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;

/**
 * Optional connection to the optiDash dashboard. The CLI writes the deployed test systems to a file that optiDash
 * reads, so the dashboard needs no access to Docker. The connection is on exactly while the file exists.
 */
public class Optidash {

    private static final ObjectMapper JSON = new ObjectMapper();

    private final Path file;

    public Optidash(Path dir) {
        this.file = dir.resolve("systems.json");
    }

    public static Optidash standard() {
        return new Optidash(Checkout.stateDir().resolve("optidash"));
    }

    public boolean enabled() {
        return Files.isRegularFile(file);
    }

    public void enable(List<DeployedSystem> systems) {
        try {
            write(systems);
        } catch (IOException e) {
            throw new UserError("Cannot write " + file + ": " + e);
        }
    }

    /** Only deletes the file: the directory is mounted into the optiDash container and has to stay. */
    public void disable() {
        try {
            Files.deleteIfExists(file);
        } catch (IOException e) {
            throw new UserError("Cannot delete " + file + ": " + e);
        }
    }

    /** Updates the file if the connection is on. A problem here must not fail the actual command. */
    public void sync() {
        if (!enabled()) {
            return;
        }
        try {
            write(DeployedSystem.list());
        } catch (IOException | UserError e) {
            System.err.println("Warning: could not update optiDash: " + e.getMessage());
        }
    }

    private void write(List<DeployedSystem> systems) throws IOException {
        ObjectNode root = JSON.createObjectNode();
        ArrayNode list = root.putArray("systems");
        for (DeployedSystem system : systems) {
            list.addObject().put("repo", system.repo()).put("branch", system.branch())
                .put("commit", system.commit()).put("port", Integer.parseInt(system.port()));
        }
        Files.createDirectories(file.getParent());
        // replace atomically, so that optiDash never reads a half-written file
        Path temp = file.resolveSibling("systems.json.tmp");
        Files.writeString(temp, root.toPrettyString() + System.lineSeparator());
        Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
    }
}
