package org.delcom.proyek.adapter.repository;

import org.delcom.proyek.domain.entity.AggregateMetricResult;
import org.delcom.proyek.domain.entity.DatePeriod;
import org.delcom.proyek.domain.entity.GroupBy;
import org.delcom.proyek.domain.entity.GroupedDataPoint;
import org.delcom.proyek.domain.entity.QueryFilters;
import org.delcom.proyek.domain.entity.QueryMetric;
import org.delcom.proyek.domain.entity.Transaction;
import org.delcom.proyek.domain.entity.TransactionType;
import org.delcom.proyek.domain.repository.ITransactionAnalyticsRepository;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * JDBC implementation of {@link ITransactionAnalyticsRepository}.
 * Every SQL query enforces {@code WHERE user_id = ?} and uses parameterized predicates.
 */
public class JdbcTransactionAnalyticsRepository implements ITransactionAnalyticsRepository {

    private final DataSource dataSource;

    public JdbcTransactionAnalyticsRepository(DataSource dataSource) {
        this.dataSource = Objects.requireNonNull(dataSource, "dataSource tidak boleh null");
    }

    @Override
    public AggregateMetricResult aggregateScalar(
            int userId,
            QueryMetric metric,
            QueryFilters filters,
            DatePeriod period
    ) {
        QueryFilters effectiveFilters = filters == null ? QueryFilters.NONE : filters;
        StringBuilder sql = new StringBuilder("SELECT ")
                .append(metricSql(metric))
                .append(" AS agg_val, COUNT(*) AS tx_count FROM transactions");
        List<Object> params = new ArrayList<>();
        appendWhereClause(sql, params, userId, effectiveFilters, period);

        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            bindParameters(ps, params);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return new AggregateMetricResult(rs.getDouble("agg_val"), rs.getLong("tx_count"));
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Gagal menjalankan agregasi transaksi.", ex);
        }
    }

    @Override
    public List<GroupedDataPoint> aggregateGrouped(
            int userId,
            QueryMetric metric,
            QueryFilters filters,
            DatePeriod period,
            GroupBy groupBy
    ) {
        if (groupBy == null || groupBy == GroupBy.NONE) {
            throw new IllegalArgumentException("GroupBy tidak boleh NONE untuk agregasi berkelompok.");
        }
        QueryFilters effectiveFilters = filters == null ? QueryFilters.NONE : filters;
        List<Object> params = new ArrayList<>();
        String aggExpr = metricSql(metric);
        StringBuilder sql = new StringBuilder();

        if (groupBy == GroupBy.CATEGORY) {
            sql.append("SELECT category AS grp_label, ").append(aggExpr)
                    .append(" AS agg_val, COUNT(*) AS tx_count FROM transactions");
            appendWhereClause(sql, params, userId, effectiveFilters, period);
            sql.append(" GROUP BY category ORDER BY agg_val DESC, category ASC");
        } else if (groupBy == GroupBy.TYPE) {
            sql.append("SELECT type AS grp_label, ").append(aggExpr)
                    .append(" AS agg_val, COUNT(*) AS tx_count FROM transactions");
            appendWhereClause(sql, params, userId, effectiveFilters, period);
            sql.append(" GROUP BY type ORDER BY agg_val DESC, type ASC");
        } else if (groupBy == GroupBy.DAY) {
            sql.append("SELECT CAST(created_at AS DATE) AS grp_day, ").append(aggExpr)
                    .append(" AS agg_val, COUNT(*) AS tx_count FROM transactions");
            appendWhereClause(sql, params, userId, effectiveFilters, period);
            sql.append(" GROUP BY CAST(created_at AS DATE) ORDER BY grp_day ASC");
        } else {
            sql.append("SELECT EXTRACT(YEAR FROM created_at) AS grp_year, ")
                    .append("EXTRACT(MONTH FROM created_at) AS grp_month, ")
                    .append(aggExpr)
                    .append(" AS agg_val, COUNT(*) AS tx_count FROM transactions");
            appendWhereClause(sql, params, userId, effectiveFilters, period);
            sql.append(" GROUP BY EXTRACT(YEAR FROM created_at), EXTRACT(MONTH FROM created_at) ")
                    .append("ORDER BY grp_year ASC, grp_month ASC");
        }

        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            bindParameters(ps, params);
            try (ResultSet rs = ps.executeQuery()) {
                List<GroupedDataPoint> points = new ArrayList<>();
                while (rs.next()) {
                    String label = readGroupLabel(rs, groupBy);
                    points.add(new GroupedDataPoint(label, rs.getDouble("agg_val"), rs.getLong("tx_count")));
                }
                return points;
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Gagal menjalankan agregasi berkelompok transaksi.", ex);
        }
    }

    @Override
    public List<Transaction> findTopTransactions(
            int userId,
            QueryFilters filters,
            DatePeriod period,
            int limit
    ) {
        QueryFilters effectiveFilters = filters == null ? QueryFilters.NONE : filters;
        StringBuilder sql = new StringBuilder(
                "SELECT id, user_id, description, amount, type, category, proof_path, created_at FROM transactions"
        );
        List<Object> params = new ArrayList<>();
        appendWhereClause(sql, params, userId, effectiveFilters, period);
        sql.append(" ORDER BY amount DESC, created_at DESC, id DESC LIMIT ?");
        params.add(limit);

        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            bindParameters(ps, params);
            try (ResultSet rs = ps.executeQuery()) {
                List<Transaction> results = new ArrayList<>();
                while (rs.next()) {
                    results.add(new Transaction(
                            rs.getInt("id"),
                            rs.getInt("user_id"),
                            rs.getString("description"),
                            rs.getLong("amount"),
                            TransactionType.valueOf(rs.getString("type")),
                            rs.getString("category"),
                            rs.getString("proof_path"),
                            rs.getTimestamp("created_at").toLocalDateTime()
                    ));
                }
                return results;
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Gagal mengambil peringkat transaksi teratas.", ex);
        }
    }

    @Override
    public List<String> findDistinctCategories(int userId) {
        String sql = "SELECT DISTINCT category FROM transactions WHERE user_id = ? ORDER BY category ASC";
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                List<String> categories = new ArrayList<>();
                while (rs.next()) {
                    categories.add(rs.getString("category"));
                }
                return categories;
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Gagal membaca daftar kategori transaksi.", ex);
        }
    }

    private static String metricSql(QueryMetric metric) {
        return switch (metric) {
            case SUM -> "COALESCE(SUM(amount), 0)";
            case AVG -> "COALESCE(AVG(CAST(amount AS DOUBLE PRECISION)), 0)";
            case COUNT -> "COUNT(*)";
            case MIN -> "COALESCE(MIN(amount), 0)";
            case MAX -> "COALESCE(MAX(amount), 0)";
        };
    }

    private static void appendWhereClause(
            StringBuilder sql,
            List<Object> params,
            int userId,
            QueryFilters filters,
            DatePeriod period
    ) {
        sql.append(" WHERE user_id = ? AND created_at >= ? AND created_at < ?");
        params.add(userId);
        params.add(Timestamp.valueOf(period.from().atStartOfDay()));
        params.add(Timestamp.valueOf(period.to().plusDays(1).atStartOfDay()));

        if (filters.type() != null) {
            sql.append(" AND type = ?");
            params.add(filters.type().name());
        }
        if (filters.category() != null) {
            sql.append(" AND LOWER(category) = LOWER(?)");
            params.add(filters.category());
        }
    }

    private static void bindParameters(PreparedStatement ps, List<Object> params) throws SQLException {
        for (int i = 0; i < params.size(); i++) {
            Object val = params.get(i);
            if (val instanceof Integer intVal) {
                ps.setInt(i + 1, intVal);
            } else if (val instanceof Timestamp tsVal) {
                ps.setTimestamp(i + 1, tsVal);
            } else {
                ps.setString(i + 1, val.toString());
            }
        }
    }

    private static String readGroupLabel(ResultSet rs, GroupBy groupBy) throws SQLException {
        if (groupBy == GroupBy.CATEGORY) {
            return rs.getString("grp_label");
        }
        if (groupBy == GroupBy.TYPE) {
            return TransactionType.valueOf(rs.getString("grp_label")).label();
        }
        if (groupBy == GroupBy.DAY) {
            return rs.getDate("grp_day").toLocalDate().toString();
        }
        return String.format("%04d-%02d", rs.getInt("grp_year"), rs.getInt("grp_month"));
    }
}
