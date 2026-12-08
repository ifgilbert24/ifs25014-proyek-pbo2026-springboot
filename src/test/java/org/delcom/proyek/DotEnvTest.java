package org.delcom.proyek;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class DotEnvTest {

    @Test
    void loadsValidEntriesAndSkipsInvalidLines(@TempDir Path tempDir) throws IOException {
        String existingKey = "DOTENV_PREEXISTING_PROP";
        System.setProperty(existingKey, "original");
        String existingEnvKey = System.getenv().keySet().stream().findFirst().orElse("PATH");

        Path envFile = tempDir.resolve(".env");
        Files.writeString(envFile, """
                # comment line
                
                MALFORMED_LINE
                =EMPTY_KEY
                =
                DOTENV_PLAIN=hello
                DOTENV_DOUBLE="world"
                DOTENV_SINGLE='value'
                DOTENV_MISMATCH="abc'
                DOTENV_SINGLE_MISMATCH='abc"
                DOTENV_SINGLE_CHAR=a
                DOTENV_PREEXISTING_PROP=overrideAttempt
                """ + existingEnvKey + "=shouldNotOverrideEnv\n");

        try {
            DotEnv.load(envFile);
            assertEquals("hello", System.getProperty("DOTENV_PLAIN"));
            assertEquals("world", System.getProperty("DOTENV_DOUBLE"));
            assertEquals("value", System.getProperty("DOTENV_SINGLE"));
            assertEquals("\"abc'", System.getProperty("DOTENV_MISMATCH"));
            assertEquals("'abc\"", System.getProperty("DOTENV_SINGLE_MISMATCH"));
            assertEquals("a", System.getProperty("DOTENV_SINGLE_CHAR"));
            assertEquals("original", System.getProperty(existingKey));
            assertNull(System.getProperty(existingEnvKey));
        } finally {
            System.clearProperty(existingKey);
            System.clearProperty("DOTENV_PLAIN");
            System.clearProperty("DOTENV_DOUBLE");
            System.clearProperty("DOTENV_SINGLE");
            System.clearProperty("DOTENV_MISMATCH");
            System.clearProperty("DOTENV_SINGLE_MISMATCH");
            System.clearProperty("DOTENV_SINGLE_CHAR");
        }
    }

    @Test
    void ignoresNullMissingAndDirectoryPaths(@TempDir Path tempDir) {
        assertDoesNotThrow(() -> DotEnv.load(null));
        assertDoesNotThrow(() -> DotEnv.load(tempDir.resolve("missing.env")));
        assertDoesNotThrow(() -> DotEnv.load(tempDir));
        assertDoesNotThrow(() -> DotEnv.load());
    }

    @Test
    void throwsUncheckedIoOnUnreadableInvalidUtf8File(@TempDir Path tempDir) throws IOException {
        Path badFile = tempDir.resolve("bad.env");
        Files.write(badFile, new byte[]{(byte) 0xFF, (byte) 0xFE, (byte) 0xFD});
        assertThrows(UncheckedIOException.class, () -> DotEnv.load(badFile));
    }
}
