package org.delcom.proyek.adapter.repository;

import org.delcom.proyek.domain.entity.Transaction;
import org.delcom.proyek.domain.entity.TransactionCategories;
import org.delcom.proyek.domain.entity.TransactionType;
import org.delcom.proyek.domain.repository.ITransactionRepository;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * JDBC implementation of {@link ITransactionRepository} ordered newest-first.
 */
public class JdbcTransactionRepository implements ITransactionRepository {

    private final DataSource dataSource;

    public JdbcTransactionRepository(DataSource dataSource) {
        this.dataSource = Objects.requireNonNull(dataSource, "dataSource tidak boleh null");
    }

    @Override
    public Transaction save(Transaction entity) {
        if (entity.getId() > 0 && findById(entity.getId()).isPresent()) {
            return update(entity);
        }
        String sql = "INSERT INTO transactions (user_id, description, amount, type, category, proof_path, created_at) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?)";
        LocalDateTime createdAt = entity.getCreatedAt();
        String category = TransactionCategories.normalize(entity.getCategory());
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, entity.getUserId());
            ps.setString(2, entity.getDescription());
            ps.setLong(3, entity.getAmount());
            ps.setString(4, entity.getType().name());
            ps.setString(5, category);
            ps.setString(6, entity.getProofPath());
            ps.setTimestamp(7, Timestamp.valueOf(createdAt));
            ps.executeUpdate();
            int generatedId = readGeneratedId(ps);
            return new Transaction(
                    generatedId,
                    entity.getUserId(),
                    entity.getDescription(),
                    entity.getAmount(),
                    entity.getType(),
                    category,
                    entity.getProofPath(),
                    createdAt
            );
        } catch (SQLException ex) {
            throw new IllegalStateException("Gagal menyimpan transaksi ke database.", ex);
        }
    }

    @Override
    public Transaction create(
            int userId,
            String description,
            long amount,
            TransactionType type,
            String category,
            String proofPath
    ) {
        Transaction draft = new Transaction(
                0,
                userId,
                description,
                amount,
                type,
                category,
                proofPath,
                LocalDateTime.now()
        );
        return save(draft);
    }

    @Override
    public Transaction update(Transaction transaction) {
        String sql = "UPDATE transactions SET description = ?, amount = ?, type = ?, category = ?, proof_path = ? WHERE id = ?";
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, transaction.getDescription());
            ps.setLong(2, transaction.getAmount());
            ps.setString(3, transaction.getType().name());
            ps.setString(4, TransactionCategories.normalize(transaction.getCategory()));
            ps.setString(5, transaction.getProofPath());
            ps.setInt(6, transaction.getId());
            ps.executeUpdate();
            return transaction;
        } catch (SQLException ex) {
            throw new IllegalStateException("Gagal memperbarui transaksi di database.", ex);
        }
    }

    @Override
    public Optional<Transaction> findById(Integer id) {
        if (id == null) {
            return Optional.empty();
        }
        String sql = "SELECT id, user_id, description, amount, type, category, proof_path, created_at "
                + "FROM transactions WHERE id = ?";
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapRow(rs)) : Optional.empty();
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Gagal membaca transaksi berdasarkan ID.", ex);
        }
    }

    @Override
    public List<Transaction> findByUserId(int userId) {
        String sql = """
                SELECT id, user_id, description, amount, type, category, proof_path, created_at
                FROM transactions
                WHERE user_id = ?
                ORDER BY created_at DESC, id DESC
                """;
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                List<Transaction> list = new ArrayList<>();
                while (rs.next()) {
                    list.add(mapRow(rs));
                }
                return list;
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Gagal membaca transaksi milik user.", ex);
        }
    }

    @Override
    public List<Transaction> findAll() {
        String sql = """
                SELECT id, user_id, description, amount, type, category, proof_path, created_at
                FROM transactions
                ORDER BY created_at DESC, id DESC
                """;
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            List<Transaction> list = new ArrayList<>();
            while (rs.next()) {
                list.add(mapRow(rs));
            }
            return list;
        } catch (SQLException ex) {
            throw new IllegalStateException("Gagal membaca seluruh transaksi.", ex);
        }
    }

    @Override
    public List<Transaction> findBy(Predicate<Transaction> predicate) {
        return findAll().stream().filter(predicate).toList();
    }

    @Override
    public boolean deleteById(Integer id) {
        if (id == null) {
            return false;
        }
        String sql = "DELETE FROM transactions WHERE id = ?";
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            return ps.executeUpdate() > 0;
        } catch (SQLException ex) {
            throw new IllegalStateException("Gagal menghapus transaksi.", ex);
        }
    }

    private int readGeneratedId(PreparedStatement ps) throws SQLException {
        try (ResultSet keys = ps.getGeneratedKeys()) {
            if (!keys.next()) {
                throw new IllegalStateException("Database tidak mengembalikan ID transaksi baru.");
            }
            return keys.getInt(1);
        }
    }

    private Transaction mapRow(ResultSet rs) throws SQLException {
        return new Transaction(
                rs.getInt("id"),
                rs.getInt("user_id"),
                rs.getString("description"),
                rs.getLong("amount"),
                TransactionType.valueOf(rs.getString("type")),
                rs.getString("category"),
                rs.getString("proof_path"),
                rs.getTimestamp("created_at").toLocalDateTime()
        );
    }
}
