package org.delcom.proyek.adapter.repository;

import org.delcom.proyek.domain.entity.Role;
import org.delcom.proyek.domain.entity.User;
import org.delcom.proyek.domain.repository.IUserRepository;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * JDBC implementation of {@link IUserRepository} backed by PostgreSQL or H2.
 */
public class JdbcUserRepository implements IUserRepository {

    private final DataSource dataSource;

    public JdbcUserRepository(DataSource dataSource) {
        this.dataSource = Objects.requireNonNull(dataSource, "dataSource tidak boleh null");
    }

    @Override
    public User save(User entity) {
        if (entity.getId() > 0 && findById(entity.getId()).isPresent()) {
            return update(entity);
        }
        String sql = "INSERT INTO users (username, password_hash, full_name, role, photo_path) VALUES (?, ?, ?, ?, ?)";
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, entity.getUsername());
            ps.setString(2, entity.getPasswordHash());
            ps.setString(3, entity.getFullName());
            ps.setString(4, entity.getRole().name());
            ps.setString(5, entity.getPhotoPath());
            ps.executeUpdate();
            int generatedId = readGeneratedId(ps);
            return new User(
                    generatedId,
                    entity.getUsername(),
                    entity.getPasswordHash(),
                    entity.getFullName(),
                    entity.getRole(),
                    entity.getPhotoPath()
            );
        } catch (SQLException ex) {
            throw new IllegalStateException("Gagal menyimpan user ke database.", ex);
        }
    }

    @Override
    public User create(String username, String passwordHash, String fullName, Role role) {
        User draft = new User(0, username, passwordHash, fullName, role, null);
        return save(draft);
    }

    @Override
    public User update(User user) {
        String sql = "UPDATE users SET password_hash = ?, full_name = ?, role = ?, photo_path = ? WHERE id = ?";
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, user.getPasswordHash());
            ps.setString(2, user.getFullName());
            ps.setString(3, user.getRole().name());
            ps.setString(4, user.getPhotoPath());
            ps.setInt(5, user.getId());
            ps.executeUpdate();
            return user;
        } catch (SQLException ex) {
            throw new IllegalStateException("Gagal memperbarui user di database.", ex);
        }
    }

    @Override
    public Optional<User> findById(Integer id) {
        if (id == null) {
            return Optional.empty();
        }
        String sql = "SELECT id, username, password_hash, full_name, role, photo_path FROM users WHERE id = ?";
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapRow(rs)) : Optional.empty();
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Gagal membaca user berdasarkan ID.", ex);
        }
    }

    @Override
    public Optional<User> findByUsername(String username) {
        if (username == null) {
            return Optional.empty();
        }
        String sql = "SELECT id, username, password_hash, full_name, role, photo_path FROM users WHERE LOWER(username) = LOWER(?)";
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, username.trim());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapRow(rs)) : Optional.empty();
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Gagal membaca user berdasarkan username.", ex);
        }
    }

    @Override
    public List<User> findAll() {
        String sql = "SELECT id, username, password_hash, full_name, role, photo_path FROM users ORDER BY id ASC";
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            List<User> users = new ArrayList<>();
            while (rs.next()) {
                users.add(mapRow(rs));
            }
            return users;
        } catch (SQLException ex) {
            throw new IllegalStateException("Gagal membaca daftar user.", ex);
        }
    }

    @Override
    public List<User> findBy(Predicate<User> predicate) {
        return findAll().stream().filter(predicate).toList();
    }

    @Override
    public boolean deleteById(Integer id) {
        if (id == null) {
            return false;
        }
        String sql = "DELETE FROM users WHERE id = ?";
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            return ps.executeUpdate() > 0;
        } catch (SQLException ex) {
            throw new IllegalStateException("Gagal menghapus user.", ex);
        }
    }

    private int readGeneratedId(PreparedStatement ps) throws SQLException {
        try (ResultSet keys = ps.getGeneratedKeys()) {
            if (!keys.next()) {
                throw new IllegalStateException("Database tidak mengembalikan ID user baru.");
            }
            return keys.getInt(1);
        }
    }

    private User mapRow(ResultSet rs) throws SQLException {
        return new User(
                rs.getInt("id"),
                rs.getString("username"),
                rs.getString("password_hash"),
                rs.getString("full_name"),
                Role.valueOf(rs.getString("role")),
                rs.getString("photo_path")
        );
    }
}
