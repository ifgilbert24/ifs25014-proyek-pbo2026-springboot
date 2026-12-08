package org.delcom.proyek.adapter.storage;

import org.delcom.proyek.domain.exception.ValidationException;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.UUID;

/**
 * Local filesystem adapter storing uploaded profile photos and transaction proofs.
 */
public class FileStorage {

    private final Path rootDir;

    public FileStorage(String uploadDir) {
        String effective = (uploadDir == null || uploadDir.isBlank()) ? "uploads" : uploadDir.trim();
        this.rootDir = Path.of(effective).toAbsolutePath().normalize();
    }

    /**
     * Persists uploaded file bytes and returns the public {@code /uploads/...} path.
     *
     * @param originalFileName client filename
     * @param content          file payload
     * @return relative URL path served under {@code /uploads/**}
     * @throws ValidationException if payload is empty
     */
    public String save(String originalFileName, byte[] content) throws ValidationException {
        if (content == null || content.length == 0) {
            throw new ValidationException("File unggahan tidak boleh kosong.");
        }
        String extension = extractExtension(originalFileName);
        String storedName = UUID.randomUUID() + extension;
        try {
            Files.createDirectories(rootDir);
            Path target = rootDir.resolve(storedName);
            Files.write(target, content);
            return "/uploads/" + storedName;
        } catch (IOException ex) {
            throw new UncheckedIOException("Gagal menyimpan file unggahan.", ex);
        }
    }

    /**
     * Resolves a stored {@code /uploads/<name>} path or filename to an absolute path under {@link #getRootDir()}.
     *
     * @param storedPath relative URL path or filename
     * @return resolved file path
     */
    public Path resolve(String storedPath) {
        String cleaned = storedPath.startsWith("/uploads/")
                ? storedPath.substring("/uploads/".length())
                : storedPath;
        return rootDir.resolve(cleaned).normalize();
    }

    public Path getRootDir() {
        return rootDir;
    }

    private static String extractExtension(String fileName) {
        if (fileName == null) {
            return ".png";
        }
        String trimmed = fileName.trim();
        int dot = trimmed.lastIndexOf('.');
        if (dot < 0 || dot == trimmed.length() - 1) {
            return ".png";
        }
        return trimmed.substring(dot).toLowerCase(Locale.ROOT);
    }
}
