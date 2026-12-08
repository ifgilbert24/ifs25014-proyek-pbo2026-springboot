package org.delcom.proyek;

import org.delcom.proyek.adapter.repository.UserRepository;
import org.delcom.proyek.domain.entity.Role;
import org.delcom.proyek.domain.entity.User;
import org.delcom.proyek.domain.exception.ValidationException;
import org.delcom.proyek.usecase.AuthUseCase;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AuthUseCaseTest {

    @Test
    void registerLoginAndSeedAdminWorkflow() throws ValidationException {
        UserRepository repo = new UserRepository();
        AuthUseCase auth = new AuthUseCase(repo);

        User registered = auth.register("budi", "secret123", "Budi Santoso");
        assertEquals(Role.USER, registered.getRole());

        User loggedIn = auth.login("budi", "secret123");
        assertEquals(registered.getId(), loggedIn.getId());

        assertThrows(ValidationException.class, () -> auth.register("budi", "secret123", "Budi Duplikat"));
        assertThrows(ValidationException.class, () -> auth.register(null, "secret123", "Nama"));
        assertThrows(ValidationException.class, () -> auth.register("ab", "secret123", "Nama"));
        assertThrows(ValidationException.class, () -> auth.register("andi", null, "Nama"));
        assertThrows(ValidationException.class, () -> auth.register("andi", "123", "Nama"));
        assertThrows(ValidationException.class, () -> auth.register("andi", "1234", null));
        assertThrows(ValidationException.class, () -> auth.register("andi", "1234", "   "));

        assertThrows(ValidationException.class, () -> auth.login(null, "1234"));
        assertThrows(ValidationException.class, () -> auth.login("  ", "1234"));
        assertThrows(ValidationException.class, () -> auth.login("budi", null));
        assertThrows(ValidationException.class, () -> auth.login("budi", ""));
        assertThrows(ValidationException.class, () -> auth.login("unknown", "1234"));
        assertThrows(ValidationException.class, () -> auth.login("budi", "wrongpass"));

        User defaultAdmin = auth.ensureRootAdmin(null, null);
        assertTrue(defaultAdmin.isAdmin());
        assertEquals("admin", defaultAdmin.getUsername());
        assertEquals("admin", auth.login("admin", "admin").getUsername());

        User blankSeedAdmin = auth.ensureRootAdmin("   ", "   ");
        assertEquals(defaultAdmin.getId(), blankSeedAdmin.getId());

        User existingRegular = auth.register("siti", "pass1234", "Siti");
        User promoted = auth.ensureRootAdmin("siti", "pass1234");
        assertTrue(promoted.isAdmin());
        assertEquals(existingRegular.getId(), promoted.getId());
    }
}
