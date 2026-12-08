package org.delcom.proyek;

import org.delcom.proyek.adapter.storage.FileStorage;
import org.delcom.proyek.domain.exception.ValidationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FileStorageTest {

    @Test
    void savesAndResolvesUploadedFiles(@TempDir Path tempDir) throws Exception {
        FileStorage storage = new FileStorage(tempDir.toString());
        assertEquals(tempDir.toAbsolutePath().normalize(), storage.getRootDir());

        assertThrows(ValidationException.class, () -> storage.save("a.png", null));
        assertThrows(ValidationException.class, () -> storage.save("a.png", new byte[0]));

        String path1 = storage.save("receipt.JPG", new byte[]{1, 2, 3});
        assertTrue(path1.startsWith("/uploads/"));
        assertTrue(path1.endsWith(".jpg"));
        assertTrue(Files.exists(storage.resolve(path1)));

        String path2 = storage.save(null, new byte[]{4, 5});
        assertTrue(path2.endsWith(".png"));

        String path3 = storage.save("noext", new byte[]{6});
        assertTrue(path3.endsWith(".png"));

        String path4 = storage.save("trailingdot.", new byte[]{7});
        assertTrue(path4.endsWith(".png"));
        assertTrue(Files.exists(storage.resolve(path4.substring("/uploads/".length()))));

        FileStorage defaultNull = new FileStorage(null);
        assertEquals("uploads", defaultNull.getRootDir().getFileName().toString());
        FileStorage defaultBlank = new FileStorage("   ");
        assertEquals("uploads", defaultBlank.getRootDir().getFileName().toString());
    }

    @Test
    void throwsUncheckedIoWhenRootPathIsRegularFile(@TempDir Path tempDir) throws Exception {
        Path regularFile = tempDir.resolve("not-a-dir");
        Files.writeString(regularFile, "blocked");
        FileStorage brokenStorage = new FileStorage(regularFile.toString());
        assertThrows(UncheckedIOException.class, () -> brokenStorage.save("test.png", new byte[]{1, 2}));
    }
}
