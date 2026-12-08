package org.delcom.proyek.usecase;

import org.delcom.proyek.domain.PasswordHasher;
import org.delcom.proyek.domain.entity.Role;
import org.delcom.proyek.domain.entity.User;
import org.delcom.proyek.domain.exception.ValidationException;
import org.delcom.proyek.domain.repository.IUserRepository;

import java.util.Objects;
import java.util.Optional;

/**
 * Use cases for user registration, login, and root administrator seeding.
 */
public class AuthUseCase {

    private final IUserRepository userRepository;

    public AuthUseCase(IUserRepository userRepository) {
        this.userRepository = Objects.requireNonNull(userRepository, "userRepository tidak boleh null");
    }

    /**
     * Registers a new regular {@link Role#USER} account.
     *
     * @param username desired username
     * @param password plaintext password
     * @param fullName display full name
     * @return persisted user
     * @throws ValidationException if input is invalid or username already exists
     */
    public User register(String username, String password, String fullName) throws ValidationException {
        String normalizedUsername = normalizeUsername(username);
        if (password == null || password.length() < 4) {
            throw new ValidationException("Password minimal 4 karakter.");
        }
        String normalizedFullName = fullName == null ? "" : fullName.trim();
        if (normalizedFullName.isEmpty()) {
            throw new ValidationException("Nama lengkap wajib diisi.");
        }
        if (userRepository.findByUsername(normalizedUsername).isPresent()) {
            throw new ValidationException("Username sudah terdaftar.");
        }
        String hash = PasswordHasher.hash(password);
        return userRepository.create(normalizedUsername, hash, normalizedFullName, Role.USER);
    }

    /**
     * Authenticates a user by username and plaintext password.
     *
     * @param username username
     * @param password plaintext password
     * @return authenticated user
     * @throws ValidationException if credentials are empty or incorrect
     */
    public User login(String username, String password) throws ValidationException {
        String normalizedUsername = username == null ? "" : username.trim();
        if (normalizedUsername.isEmpty() || password == null || password.isEmpty()) {
            throw new ValidationException("Username dan password wajib diisi.");
        }
        User user = userRepository.findByUsername(normalizedUsername)
                .orElseThrow(() -> new ValidationException("Username atau password salah."));
        if (!PasswordHasher.matches(password, user.getPasswordHash())) {
            throw new ValidationException("Username atau password salah.");
        }
        return user;
    }

    /**
     * Ensures the configured root administrator exists in storage.
     *
     * @param username root username
     * @param password root password
     * @return existing or newly created admin user
     */
    public User ensureRootAdmin(String username, String password) {
        String effectiveUsername = (username == null || username.isBlank()) ? "admin" : username.trim();
        String effectivePassword = (password == null || password.isBlank()) ? "admin" : password;
        Optional<User> existing = userRepository.findByUsername(effectiveUsername);
        if (existing.isPresent()) {
            User user = existing.get();
            if (!user.isAdmin()) {
                user.setRole(Role.ADMIN);
                return userRepository.update(user);
            }
            return user;
        }
        return userRepository.create(
                effectiveUsername,
                PasswordHasher.hash(effectivePassword),
                "Administrator",
                Role.ADMIN
        );
    }

    private String normalizeUsername(String username) throws ValidationException {
        String trimmed = username == null ? "" : username.trim();
        if (trimmed.length() < 3) {
            throw new ValidationException("Username minimal 3 karakter.");
        }
        return trimmed;
    }
}
