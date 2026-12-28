package de.enessosa.testing;

import java.io.IOException;
import java.io.OutputStream;
import java.lang.ProcessBuilder.Redirect;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/** Runs external programs (git, gh, docker). */
public final class Shell {

    public record Result(int exitCode, String output) {
        public boolean ok() {
            return exitCode == 0;
        }
    }

    private Shell() { }

    /** Captures stdout; stderr goes to the terminal or is discarded. */
    public static Result capture(boolean showErrors, String... command) {
        return start(List.of(command), null, null, null, true, showErrors);
    }

    /** Like {@link #capture}, but fails on a non-zero exit code. */
    public static String output(String... command) {
        Result result = capture(true, command);
        if (!result.ok()) {
            throw new UserError(command[0] + " " + command[1] + " failed");
        }
        return result.output().strip();
    }

    /**
     * @param env complete environment of the program, null = inherit
     * @param stdin input, null = inherit the terminal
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
            throw new UserError(command.getFirst() + " could not be executed: " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new UserError("aborted");
        }
    }
}
