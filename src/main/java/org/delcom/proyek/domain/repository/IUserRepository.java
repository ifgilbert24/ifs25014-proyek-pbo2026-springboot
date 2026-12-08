package org.delcom.proyek.domain.repository;

import org.delcom.proyek.domain.entity.Role;
import org.delcom.proyek.domain.entity.User;

import java.util.Optional;

/**
 * Repository port for managing {@link User} accounts.
 */
public interface IUserRepository extends IRepository<User, Integer> {

    Optional<User> findByUsername(String username);

    User create(String username, String passwordHash, String fullName, Role role);

    User update(User user);
}
