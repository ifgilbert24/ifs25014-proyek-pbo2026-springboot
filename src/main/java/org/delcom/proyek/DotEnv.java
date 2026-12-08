package org.delcom.proyek;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Loads key-value pairs from a local {@code .env} file into JVM system properties
 * without overriding variables already supplied by the OS environment or JVM flags.
 */
public final class DotEnv {

    private DotEnv() {
    }

    /**
     * Loads {@code .env} from the current working directory if present.
     */
    public static void load() {
        load(Path.of(".env"));
    }

    /**
     * Loads environment variables from the given file path if it exists.
     *
     * @param path path to the {@code .env} file
     */
    public static void load(Path path) {
        if (path == null || !Files.exists(path) || !Files.isRegularFile(path)) {
            return;
        }
        try {
            List<String> lines = Files.readAllLines(path, StandardCharsets.UTF_8);
            for (String rawLine : lines) {
                String line = rawLine.trim();
                if (line.isEmpty() || line.startsWith("#")) {
                    continue;
                }
                int eqIndex = line.indexOf('=');
                if (eqIndex <= 0) {
                    continue;
                }
                String key = line.substring(0, eqIndex).trim();
                String value = stripQuotes(line.substring(eqIndex + 1).trim());
                if (System.getenv(key) == null && System.getProperty(key) == null) {
                    System.setProperty(key, value);
                }
            }
        } catch (IOException ex) {
            throw new UncheckedIOException("Failed to read .env file: " + path, ex);
        }
    }

    private static String stripQuotes(String value) {
        if (value.length() >= 2) {
            boolean doubleQuoted = value.startsWith("\"") && value.endsWith("\"");
            boolean singleQuoted = value.startsWith("'") && value.endsWith("'");
            if (doubleQuoted || singleQuoted) {
                return value.substring(1, value.length() - 1);
            }
        }
        return value;
    }
}
