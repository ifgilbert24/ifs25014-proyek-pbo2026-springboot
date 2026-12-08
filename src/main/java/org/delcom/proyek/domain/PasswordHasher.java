package org.delcom.proyek.domain;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * Utility for hashing and verifying passwords using SHA-256 hex encoding.
 */
public final class PasswordHasher {

    private PasswordHasher() {
    }

    /**
     * Hashes a raw password using SHA-256.
     *
     * @param raw plaintext password
     * @return lowercase hexadecimal SHA-256 digest
     */
    public static String hash(String raw) {
        return hash(raw, "SHA-256");
    }

    public static String hash(String raw, String algorithm) {
        if (raw == null) {
            throw new IllegalArgumentException("Password tidak boleh null");
        }
        try {
            MessageDigest digest = MessageDigest.getInstance(algorithm);
            byte[] encoded = digest.digest(raw.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(encoded.length * 2);
            for (byte b : encoded) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("Algoritma hash tidak tersedia: " + algorithm, ex);
        }
    }

    /**
     * Verifies a raw password against an expected SHA-256 hex digest.
     *
     * @param raw          plaintext password
     * @param expectedHash stored hex digest
     * @return {@code true} if the hashes match
     */
    public static boolean matches(String raw, String expectedHash) {
        if (raw == null || expectedHash == null) {
            return false;
        }
        return MessageDigest.isEqual(
                hash(raw).getBytes(StandardCharsets.UTF_8),
                expectedHash.getBytes(StandardCharsets.UTF_8)
        );
    }
}
