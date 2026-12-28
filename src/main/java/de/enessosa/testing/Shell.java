package de.enessosa.testing;

import java.io.IOException;
import java.io.OutputStream;
import java.lang.ProcessBuilder.Redirect;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/** Startet externe Programme (git, gh, docker). */
public final class Shell {

    public record Result(int exitCode, String output) {
        public boolean ok() {
            return exitCode == 0;
        }
    }

    private Shell() { }

    /** Fängt stdout ab, Fehlerausgaben gehen ans Terminal oder werden verworfen. */
    public static Result capture(boolean showErrors, String... command) {
        return start(List.of(command), null, null, null, true, showErrors);
    }

    /** Wie {@link #capture}, bricht aber bei einem Fehler ab. */
    public static String output(String... command) {
        Result result = capture(true, command);
        if (!result.ok()) {
            throw new UserError(command[0] + " " + command[1] + " ist fehlgeschlagen");
        }
        return result.output().strip();
    }

    /**
     * @param env vollständige Umgebung des Programms, null = eigene Umgebung erben
     * @param stdin Eingabe, null = Terminal erben
     */
    static Result start(List<String> command, Path dir, Map<String, String> env, String stdin, boolean capture,
        boolean showErrors) {
        ProcessBuilder builder = new ProcessBuilder(command)
            .redirectInput(stdin == null ? Redirect.INHERIT : Redirect.PIPE)
            .redirectOutput(capture ? Redirect.PIPE : Redirect.INHERIT)
            .redirectError(showErrors ? Redirect.INHERIT : Redirect.DISCARD);
        if (dir != null) {
            builder.directory(dir.toFile());
        }
        if (env != null) {
            builder.environment().clear();
            builder.environment().putAll(env);
        }
        try {
            Process process = builder.start();
            if (stdin != null) {
                try (OutputStream out = process.getOutputStream()) {
                    out.write(stdin.getBytes(StandardCharsets.UTF_8));
                }
            }
            String output = capture
                ? new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8) : "";
            return new Result(process.waitFor(), output);
        } catch (IOException e) {
            throw new UserError(command.getFirst() + " konnte nicht ausgeführt werden: " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new UserError("abgebrochen");
        }
    }
}
