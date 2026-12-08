package org.delcom.proyek.usecase;

import org.delcom.proyek.domain.PasswordHasher;
import org.delcom.proyek.domain.entity.User;
import org.delcom.proyek.domain.exception.EntityNotFoundException;
import org.delcom.proyek.domain.exception.ValidationException;
import org.delcom.proyek.domain.repository.IUserRepository;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Use cases for listing users and managing user profiles.
 */
public class UserUseCase {

    private final IUserRepository userRepository;

    public UserUseCase(IUserRepository userRepository) {
        this.userRepository = Objects.requireNonNull(userRepository, "userRepository tidak boleh null");
    }

    /**
     * Lists all registered users sorted by ID ascending.
     *
     * @return all users
     */
    public List<User> listUsers() {
        return userRepository.findAll().stream()
                .sorted(Comparator.comparingInt(User::getId))
                .toList();
    }

    /**
     * Finds a user by ID.
     *
     * @param userId user identifier
     * @return user entity
     * @throws ValidationException     if {@code userId <= 0}
     * @throws EntityNotFoundException if user does not exist
     */
    public User getUser(int userId) throws ValidationException, EntityNotFoundException {
        if (userId <= 0) {
            throw new ValidationException("ID pengguna tidak valid.");
        }
        return userRepository.findById(userId)
                .orElseThrow(() -> new EntityNotFoundException("Pengguna dengan ID " + userId + " tidak ditemukan."));
    }

    /**
     * Updates a user's full name and optionally their password.
     *
     * @param userId      user identifier
     * @param fullName    new non-blank full name
     * @param newPassword optional new password (ignored if null/blank)
     * @return updated user
     * @throws ValidationException     if input is invalid
     * @throws EntityNotFoundException if user does not exist
     */
    public User updateProfile(int userId, String fullName, String newPassword)
            throws ValidationException, EntityNotFoundException {
        User user = getUser(userId);
        String trimmedName = fullName == null ? "" : fullName.trim();
        if (trimmedName.isEmpty()) {
            throw new ValidationException("Nama lengkap wajib diisi.");
        }
        user.setFullName(trimmedName);
        if (newPassword != null && !newPassword.isBlank()) {
            if (newPassword.length() < 4) {
                throw new ValidationException("Password baru minimal 4 karakter.");
            }
            user.setPasswordHash(PasswordHasher.hash(newPassword));
        }
        return userRepository.update(user);
    }

    /**
     * Updates a user's profile photo URL/path.
     *
     * @param userId    user identifier
     * @param photoPath stored relative URL path
     * @return updated user
     * @throws ValidationException     if input is invalid
     * @throws EntityNotFoundException if user does not exist
     */
    public User updatePhoto(int userId, String photoPath) throws ValidationException, EntityNotFoundException {
        User user = getUser(userId);
        String normalizedPath = photoPath == null ? "" : photoPath.trim();
        if (normalizedPath.isEmpty()) {
            throw new ValidationException("Path foto profil tidak boleh kosong.");
        }
        user.setPhotoPath(normalizedPath);
        return userRepository.update(user);
    }
}
