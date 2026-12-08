package org.delcom.proyek.adapter.repository;

import org.delcom.proyek.domain.entity.NlBiAdminStats;
import org.delcom.proyek.domain.entity.NlQuestionRecord;
import org.delcom.proyek.domain.entity.QuestionStatus;
import org.delcom.proyek.domain.repository.INlQuestionRepository;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * JDBC implementation of {@link INlQuestionRepository}.
 */
public class JdbcNlQuestionRepository implements INlQuestionRepository {

    private final DataSource dataSource;

    public JdbcNlQuestionRepository(DataSource dataSource) {
        this.dataSource = Objects.requireNonNull(dataSource, "dataSource tidak boleh null");
    }

    @Override
    public NlQuestionRecord save(NlQuestionRecord record) {
        String sql = """
                INSERT INTO nl_questions
                    (user_id, question, plan_json, status, duration_ms, model, rating, feedback_comment, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;
        LocalDateTime createdAt = record.createdAt() == null ? LocalDateTime.now() : record.createdAt();
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, record.userId());
            ps.setString(2, record.question());
            ps.setString(3, record.planJson());
            ps.setString(4, record.status().name());
            ps.setLong(5, record.durationMs());
            ps.setString(6, record.model());
            if (record.rating() == null) {
                ps.setNull(7, Types.INTEGER);
            } else {
                ps.setInt(7, record.rating());
            }
            ps.setString(8, record.feedbackComment());
            ps.setTimestamp(9, Timestamp.valueOf(createdAt));
            ps.executeUpdate();
            int generatedId = readGeneratedId(ps);
            return new NlQuestionRecord(
                    generatedId,
                    record.userId(),
                    record.question(),
                    record.planJson(),
                    record.status(),
                    record.durationMs(),
                    record.model(),
                    record.rating(),
                    record.feedbackComment(),
                    createdAt
            );
        } catch (SQLException ex) {
            throw new IllegalStateException("Gagal menyimpan riwayat pertanyaan NL-BI.", ex);
        }
    }

    @Override
    public Optional<NlQuestionRecord> findById(int id) {
        String sql = """
                SELECT id, user_id, question, plan_json, status, duration_ms, model, rating, feedback_comment, created_at
                FROM nl_questions
                WHERE id = ?
                """;
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapRow(rs)) : Optional.empty();
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Gagal membaca pertanyaan NL-BI berdasarkan ID.", ex);
        }
    }

    @Override
    public List<NlQuestionRecord> findByUserId(int userId, int limit) {
        String sql = """
                SELECT id, user_id, question, plan_json, status, duration_ms, model, rating, feedback_comment, created_at
                FROM nl_questions
                WHERE user_id = ?
                ORDER BY created_at DESC, id DESC
                LIMIT ?
                """;
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, userId);
            ps.setInt(2, limit);
            try (ResultSet rs = ps.executeQuery()) {
                List<NlQuestionRecord> rows = new ArrayList<>();
                while (rs.next()) {
                    rows.add(mapRow(rs));
                }
                return rows;
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Gagal membaca riwayat pertanyaan NL-BI pengguna.", ex);
        }
    }

    @Override
    public boolean updateRating(int id, int userId, int rating, String feedbackComment) {
        String sql = "UPDATE nl_questions SET rating = ?, feedback_comment = ? WHERE id = ? AND user_id = ?";
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, rating);
            ps.setString(2, feedbackComment);
            ps.setInt(3, id);
            ps.setInt(4, userId);
            return ps.executeUpdate() > 0;
        } catch (SQLException ex) {
            throw new IllegalStateException("Gagal menyimpan penilaian jawaban NL-BI.", ex);
        }
    }

    @Override
    public boolean deleteByIdAndUserId(int id, int userId) {
        String sql = "DELETE FROM nl_questions WHERE id = ? AND user_id = ?";
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            ps.setInt(2, userId);
            return ps.executeUpdate() > 0;
        } catch (SQLException ex) {
            throw new IllegalStateException("Gagal menghapus riwayat pertanyaan NL-BI.", ex);
        }
    }

    @Override
    public NlBiAdminStats computeAdminStats() {
        String sql = "SELECT status, duration_ms, model, rating FROM nl_questions";
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            List<NlBiAdminStatsCalculator.Sample> samples = new ArrayList<>();
            while (rs.next()) {
                int rawRating = rs.getInt("rating");
                Integer rating = rs.wasNull() ? null : rawRating;
                samples.add(new NlBiAdminStatsCalculator.Sample(
                        QuestionStatus.valueOf(rs.getString("status")),
                        rs.getLong("duration_ms"),
                        rs.getString("model"),
                        rating
                ));
            }
            return NlBiAdminStatsCalculator.compute(samples);
        } catch (SQLException ex) {
            throw new IllegalStateException("Gagal menghitung statistik admin NL-BI.", ex);
        }
    }

    private int readGeneratedId(PreparedStatement ps) throws SQLException {
        try (ResultSet keys = ps.getGeneratedKeys()) {
            if (!keys.next()) {
                throw new IllegalStateException("Database tidak mengembalikan ID pertanyaan NL-BI baru.");
            }
            return keys.getInt(1);
        }
    }

    private NlQuestionRecord mapRow(ResultSet rs) throws SQLException {
        int rawRating = rs.getInt("rating");
        Integer rating = rs.wasNull() ? null : rawRating;
        return new NlQuestionRecord(
                rs.getInt("id"),
                rs.getInt("user_id"),
                rs.getString("question"),
                rs.getString("plan_json"),
                QuestionStatus.valueOf(rs.getString("status")),
                rs.getLong("duration_ms"),
                rs.getString("model"),
                rating,
                rs.getString("feedback_comment"),
                rs.getTimestamp("created_at").toLocalDateTime()
        );
    }
}
