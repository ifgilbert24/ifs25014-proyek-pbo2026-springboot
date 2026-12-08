package org.delcom.proyek;

import org.delcom.proyek.domain.PasswordHasher;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PasswordHasherTest {

    @Test
    void hashesAndMatchesPasswords() {
        String hash = PasswordHasher.hash("rahasia123");
        assertEquals(64, hash.length());
        assertTrue(PasswordHasher.matches("rahasia123", hash));
        assertFalse(PasswordHasher.matches("salah", hash));
        assertFalse(PasswordHasher.matches(null, hash));
        assertFalse(PasswordHasher.matches("rahasia123", null));
    }

    @Test
    void rejectsNullRawPasswordAndInvalidAlgorithm() {
        assertThrows(IllegalArgumentException.class, () -> PasswordHasher.hash(null));
        assertThrows(IllegalStateException.class, () -> PasswordHasher.hash("abc", "NO-SUCH-ALG"));
    }
}
