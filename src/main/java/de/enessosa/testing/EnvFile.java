package de.enessosa.testing;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Liest einfache .env-Dateien (KEY=VALUE, optional in Anführungszeichen). */
public final class EnvFile {

    private static final Pattern LINE =
        Pattern.compile("\\s*(?:export\\s+)?([A-Za-z_][A-Za-z0-9_]*)\\s*=\\s*(.*?)\\s*");

    private EnvFile() { }

    public static Map<String, String> read(Path file) {
        if (file == null) {
            return Map.of();
        }
        try {
            return parse(Files.readAllLines(file));
        } catch (IOException e) {
            throw new UserError("Prod-.env nicht lesbar: " + file);
        }
    }

    static Map<String, String> parse(List<String> lines) {
        Map<String, String> vars = new LinkedHashMap<>();
        for (String line : lines) {
            Matcher m = LINE.matcher(line);
            if (m.matches()) {
                vars.put(m.group(1), unquote(m.group(2)));
            }
        }
        return vars;
    }

    private static String unquote(String value) {
        if (!value.isEmpty() && (value.charAt(0) == '"' || value.charAt(0) == '\'')) {
            int end = value.indexOf(value.charAt(0), 1);
            if (end > 0) {
                return value.substring(1, end);
            }
        }
        // Kommentar hinter einem Wert ohne Anführungszeichen
        return value.replaceFirst("(^|\\s+)#.*$", "");
    }
}
