package org.delcom.proyek;

import org.delcom.proyek.adapter.repository.UserRepository;
import org.delcom.proyek.domain.PasswordHasher;
import org.delcom.proyek.domain.entity.Role;
import org.delcom.proyek.domain.entity.User;
import org.delcom.proyek.domain.exception.EntityNotFoundException;
import org.delcom.proyek.domain.exception.ValidationException;
import org.delcom.proyek.usecase.UserUseCase;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UserUseCaseTest {

    @Test
    void listsGetsAndUpdatesProfileAndPhoto() throws Exception {
        UserRepository repo = new UserRepository();
        User u2 = repo.create("user2", PasswordHasher.hash("1234"), "User Dua", Role.USER);
        UserUseCase useCase = new UserUseCase(repo);

        assertEquals(1, useCase.listUsers().size());
        assertEquals("User Dua", useCase.getUser(u2.getId()).getFullName());

        assertThrows(ValidationException.class, () -> useCase.getUser(0));
        assertThrows(EntityNotFoundException.class, () -> useCase.getUser(999));

        User renamedOnly = useCase.updateProfile(u2.getId(), "User Dua Baru", null);
        assertEquals("User Dua Baru", renamedOnly.getFullName());
        assertTrue(PasswordHasher.matches("1234", renamedOnly.getPasswordHash()));

        User renamedBlankPass = useCase.updateProfile(u2.getId(), "User Dua Lagi", "   ");
        assertTrue(PasswordHasher.matches("1234", renamedBlankPass.getPasswordHash()));

        User updatedPass = useCase.updateProfile(u2.getId(), "User Final", "newpass");
        assertTrue(PasswordHasher.matches("newpass", updatedPass.getPasswordHash()));

        assertThrows(ValidationException.class, () -> useCase.updateProfile(u2.getId(), null, null));
        assertThrows(ValidationException.class, () -> useCase.updateProfile(u2.getId(), "   ", null));
        assertThrows(ValidationException.class, () -> useCase.updateProfile(u2.getId(), "Valid", "12"));

        User withPhoto = useCase.updatePhoto(u2.getId(), "/uploads/avatar.png");
        assertEquals("/uploads/avatar.png", withPhoto.getPhotoPath());
        assertThrows(ValidationException.class, () -> useCase.updatePhoto(u2.getId(), null));
        assertThrows(ValidationException.class, () -> useCase.updatePhoto(u2.getId(), "   "));
    }
}
