package org.delcom.proyek.adapter.repository;

import org.delcom.proyek.domain.entity.PinnedInsight;
import org.delcom.proyek.domain.repository.IPinnedInsightRepository;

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

/**
 * JDBC implementation of {@link IPinnedInsightRepository}.
 */
public class JdbcPinnedInsightRepository implements IPinnedInsightRepository {

    private final DataSource dataSource;

    public JdbcPinnedInsightRepository(DataSource dataSource) {
        this.dataSource = Objects.requireNonNull(dataSource, "dataSource tidak boleh null");
    }

    @Override
    public PinnedInsight save(PinnedInsight insight) {
        String sql = """
                INSERT INTO pinned_insights (user_id, title, question, plan_json, created_at)
                VALUES (?, ?, ?, ?, ?)
                """;
        LocalDateTime createdAt = insight.createdAt() == null ? LocalDateTime.now() : insight.createdAt();
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, insight.userId());
            ps.setString(2, insight.title());
            ps.setString(3, insight.question());
            ps.setString(4, insight.planJson());
            ps.setTimestamp(5, Timestamp.valueOf(createdAt));
            ps.executeUpdate();
            int generatedId = readGeneratedId(ps);
            return new PinnedInsight(
                    generatedId,
                    insight.userId(),
                    insight.title(),
                    insight.question(),
                    insight.planJson(),
                    createdAt
            );
        } catch (SQLException ex) {
            throw new IllegalStateException("Gagal menyimpan insight dashboard ke database.", ex);
        }
    }

    @Override
    public List<PinnedInsight> findByUserId(int userId) {
        String sql = """
                SELECT id, user_id, title, question, plan_json, created_at
                FROM pinned_insights
                WHERE user_id = ?
                ORDER BY created_at DESC, id DESC
                """;
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                List<PinnedInsight> rows = new ArrayList<>();
                while (rs.next()) {
                    rows.add(new PinnedInsight(
                            rs.getInt("id"),
                            rs.getInt("user_id"),
                            rs.getString("title"),
                            rs.getString("question"),
                            rs.getString("plan_json"),
                            rs.getTimestamp("created_at").toLocalDateTime()
                    ));
                }
                return rows;
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Gagal membaca daftar insight dashboard.", ex);
        }
    }

    @Override
    public boolean deleteByIdAndUserId(int id, int userId) {
        String sql = "DELETE FROM pinned_insights WHERE id = ? AND user_id = ?";
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            ps.setInt(2, userId);
            return ps.executeUpdate() > 0;
        } catch (SQLException ex) {
            throw new IllegalStateException("Gagal menghapus insight dashboard.", ex);
        }
    }

    private int readGeneratedId(PreparedStatement ps) throws SQLException {
        try (ResultSet keys = ps.getGeneratedKeys()) {
            if (!keys.next()) {
                throw new IllegalStateException("Database tidak mengembalikan ID insight baru.");
            }
            return keys.getInt(1);
        }
    }
}
