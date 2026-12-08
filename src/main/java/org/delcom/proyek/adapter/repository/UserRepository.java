package org.delcom.proyek.adapter.repository;

import org.delcom.proyek.domain.entity.Role;
import org.delcom.proyek.domain.entity.User;
import org.delcom.proyek.domain.repository.IUserRepository;

import java.util.Optional;

/**
 * In-memory {@link IUserRepository} adapter for fast unit testing.
 */
public class UserRepository extends InMemoryRepository<User> implements IUserRepository {

    @Override
    protected int getId(User entity) {
        return entity.getId();
    }

    @Override
    public synchronized Optional<User> findByUsername(String username) {
        if (username == null) {
            return Optional.empty();
        }
        return findBy(u -> u.getUsername().equalsIgnoreCase(username.trim())).stream().findFirst();
    }

    @Override
    public synchronized User create(String username, String passwordHash, String fullName, Role role) {
        User user = new User(nextId(), username, passwordHash, fullName, role, null);
        return save(user);
    }

    @Override
    public synchronized User update(User user) {
        return save(user);
    }
}
