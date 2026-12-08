package org.delcom.proyek;

import org.delcom.proyek.adapter.repository.InMemoryNlQuestionRepository;
import org.delcom.proyek.adapter.repository.InMemoryTransactionAnalyticsRepository;
import org.delcom.proyek.adapter.repository.JdbcNlQuestionRepository;
import org.delcom.proyek.adapter.repository.JdbcTransactionAnalyticsRepository;
import org.delcom.proyek.adapter.repository.JdbcTransactionRepository;
import org.delcom.proyek.adapter.repository.JdbcUserRepository;
import org.delcom.proyek.adapter.repository.SchemaInitializer;
import org.delcom.proyek.adapter.repository.TransactionRepository;
import org.delcom.proyek.domain.entity.AggregateMetricResult;
import org.delcom.proyek.domain.entity.DatePeriod;
import org.delcom.proyek.domain.entity.GroupBy;
import org.delcom.proyek.domain.entity.GroupedDataPoint;
import org.delcom.proyek.domain.entity.NlBiAdminStats;
import org.delcom.proyek.domain.entity.NlQuestionRecord;
import org.delcom.proyek.domain.entity.QueryFilters;
import org.delcom.proyek.domain.entity.QueryMetric;
import org.delcom.proyek.domain.entity.QuestionStatus;
import org.delcom.proyek.domain.entity.Role;
import org.delcom.proyek.domain.entity.Transaction;
import org.delcom.proyek.domain.entity.TransactionType;
import org.delcom.proyek.domain.entity.User;
import org.delcom.proyek.domain.repository.ITransactionAnalyticsRepository;
import org.delcom.proyek.domain.repository.ITransactionRepository;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.Test;

import javax.sql.DataSource;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class JdbcNlBiRepositoryTest {

    private DataSource createH2(String name) {
        JdbcDataSource ds = new JdbcDataSource();
        ds.setURL("jdbc:h2:mem:" + name + ";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1");
        ds.setUser("sa");
        ds.setPassword("");
        SchemaInitializer.initialize(ds);
        return ds;
    }

    @Test
    void jdbcAndInMemoryAnalyticsProduceIdenticalResults() {
        DataSource ds = createH2("nlbi_analytics_h2");
        JdbcUserRepository userRepo = new JdbcUserRepository(ds);
        JdbcTransactionRepository jdbcTxRepo = new JdbcTransactionRepository(ds);
        TransactionRepository memTxRepo = new TransactionRepository();

        User alice = userRepo.create("alice", "h1", "Alice", Role.USER);
        User bob = userRepo.create("bob", "h2", "Bob", Role.USER);

        seedBoth(jdbcTxRepo, memTxRepo, alice.getId(), "Gaji", 5_000_000L, TransactionType.INCOME, "Gaji", LocalDateTime.of(2026, 11, 1, 9, 0));
        seedBoth(jdbcTxRepo, memTxRepo, alice.getId(), "Nasi Goreng", 30_000L, TransactionType.EXPENSE, "Makanan", LocalDateTime.of(2026, 11, 10, 12, 0));
        seedBoth(jdbcTxRepo, memTxRepo, alice.getId(), "Kopi", 20_000L, TransactionType.EXPENSE, "Makanan", LocalDateTime.of(2026, 11, 10, 15, 0));
        seedBoth(jdbcTxRepo, memTxRepo, alice.getId(), "Ojek", 50_000L, TransactionType.EXPENSE, "Transport", LocalDateTime.of(2026, 10, 15, 8, 0));
        seedBoth(jdbcTxRepo, memTxRepo, bob.getId(), "Rahasia Bob", 9_999_999L, TransactionType.EXPENSE, "Hiburan", LocalDateTime.of(2026, 11, 10, 10, 0));

        JdbcTransactionAnalyticsRepository jdbcAnalytics = new JdbcTransactionAnalyticsRepository(ds);
        InMemoryTransactionAnalyticsRepository memAnalytics = new InMemoryTransactionAnalyticsRepository(memTxRepo);
        DatePeriod nov = new DatePeriod("Nov", LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30));
        DatePeriod octNov = new DatePeriod("Okt-Nov", LocalDate.of(2026, 10, 1), LocalDate.of(2026, 11, 30));

        for (ITransactionAnalyticsRepository repo : List.of(jdbcAnalytics, memAnalytics)) {
            assertEquals(5_000_000.0 + 30_000.0 + 20_000.0,
                    repo.aggregateScalar(alice.getId(), QueryMetric.SUM, null, nov).value());
            QueryFilters foodFilter = new QueryFilters(TransactionType.EXPENSE, "Makanan");
            assertEquals(new AggregateMetricResult(50_000.0, 2), repo.aggregateScalar(alice.getId(), QueryMetric.SUM, foodFilter, nov));
            assertEquals(new AggregateMetricResult(25_000.0, 2), repo.aggregateScalar(alice.getId(), QueryMetric.AVG, foodFilter, nov));
            assertEquals(new AggregateMetricResult(2.0, 2), repo.aggregateScalar(alice.getId(), QueryMetric.COUNT, foodFilter, nov));
            assertEquals(new AggregateMetricResult(20_000.0, 2), repo.aggregateScalar(alice.getId(), QueryMetric.MIN, foodFilter, nov));
            assertEquals(new AggregateMetricResult(30_000.0, 2), repo.aggregateScalar(alice.getId(), QueryMetric.MAX, foodFilter, nov));
            assertEquals(new AggregateMetricResult(0.0, 0), repo.aggregateScalar(alice.getId(), QueryMetric.SUM,
                    new QueryFilters(TransactionType.EXPENSE, "TidakAda"), nov));

            List<GroupedDataPoint> byCategory = repo.aggregateGrouped(alice.getId(), QueryMetric.SUM, null, octNov, GroupBy.CATEGORY);
            assertEquals(3, byCategory.size());
            assertEquals("Gaji", byCategory.getFirst().label());

            List<GroupedDataPoint> byType = repo.aggregateGrouped(alice.getId(), QueryMetric.SUM, QueryFilters.NONE, octNov, GroupBy.TYPE);
            assertEquals(2, byType.size());

            List<GroupedDataPoint> byDay = repo.aggregateGrouped(alice.getId(), QueryMetric.SUM, QueryFilters.NONE, nov, GroupBy.DAY);
            assertEquals(2, byDay.size());

            List<GroupedDataPoint> byMonth = repo.aggregateGrouped(alice.getId(), QueryMetric.SUM, new QueryFilters(TransactionType.EXPENSE, null), octNov, GroupBy.MONTH);
            assertEquals(2, byMonth.size());
            assertEquals("2026-10", byMonth.get(0).label());
            assertEquals("2026-11", byMonth.get(1).label());

            List<Transaction> top = repo.findTopTransactions(alice.getId(), null, octNov, 2);
            assertEquals(2, top.size());
            assertEquals(5_000_000L, top.getFirst().getAmount());

            List<String> categories = repo.findDistinctCategories(alice.getId());
            assertEquals(List.of("Gaji", "Makanan", "Transport"), categories);

            assertThrows(IllegalArgumentException.class, () -> repo.aggregateGrouped(alice.getId(), QueryMetric.SUM, null, nov, null));
            assertThrows(IllegalArgumentException.class, () -> repo.aggregateGrouped(alice.getId(), QueryMetric.SUM, null, nov, GroupBy.NONE));
        }
    }

    @Test
    void jdbcAndInMemoryQuestionHistoryAndAdminStats() {
        DataSource ds = createH2("nlbi_questions_h2");
        JdbcUserRepository userRepo = new JdbcUserRepository(ds);
        User alice = userRepo.create("alice", "h1", "Alice", Role.USER);
        User bob = userRepo.create("bob", "h2", "Bob", Role.USER);

        JdbcNlQuestionRepository jdbcRepo = new JdbcNlQuestionRepository(ds);
        InMemoryNlQuestionRepository memRepo = new InMemoryNlQuestionRepository();

        assertEquals(0L, jdbcRepo.computeAdminStats().totalQuestions());
        assertEquals(0L, memRepo.computeAdminStats().totalQuestions());

        for (var repo : List.of(jdbcRepo, memRepo)) {
            NlQuestionRecord r1 = repo.save(new NlQuestionRecord(0, alice.getId(), "Q1", "{}", QuestionStatus.SUCCESS, 100L, "m1", null, null, null));
            NlQuestionRecord r2 = repo.save(new NlQuestionRecord(0, alice.getId(), "Q2", "{}", QuestionStatus.EMPTY, 200L, "m1", 1, "bagus", LocalDateTime.now()));
            NlQuestionRecord r3 = repo.save(new NlQuestionRecord(0, bob.getId(), "Q3", "{}", QuestionStatus.CLARIFY, 300L, "m2", -1, "kurang", LocalDateTime.now()));
            repo.save(new NlQuestionRecord(0, bob.getId(), "Q4", "{}", QuestionStatus.OUT_OF_SCOPE, 400L, "m2", null, null, LocalDateTime.now()));
            repo.save(new NlQuestionRecord(0, bob.getId(), "Q5", null, QuestionStatus.FAILED, 500L, "m2", null, null, LocalDateTime.now()));

            assertTrue(repo.findById(r1.id()).isPresent());
            assertTrue(repo.findById(99999).isEmpty());
            assertEquals(2, repo.findByUserId(alice.getId(), 10).size());

            assertTrue(repo.updateRating(r1.id(), alice.getId(), 1, "mantap"));
            assertFalse(repo.updateRating(r1.id(), bob.getId(), -1, "hacker"));
            assertFalse(repo.updateRating(99999, alice.getId(), 1, "missing"));
            assertEquals(1, repo.findById(r1.id()).orElseThrow().rating());

            NlBiAdminStats stats = repo.computeAdminStats();
            assertEquals(5L, stats.totalQuestions());
            assertEquals(1L, stats.successCount());
            assertEquals(1L, stats.emptyCount());
            assertEquals(1L, stats.clarifyCount());
            assertEquals(1L, stats.outOfScopeCount());
            assertEquals(1L, stats.failedCount());
            assertEquals(500L, stats.p95DurationMs());
            assertEquals(3L, stats.ratedCount());
            assertEquals(2L, stats.positiveRatingCount());

            assertFalse(repo.deleteByIdAndUserId(r1.id(), bob.getId()));
            assertFalse(repo.deleteByIdAndUserId(99999, alice.getId()));
            assertTrue(repo.deleteByIdAndUserId(r1.id(), alice.getId()));
            assertTrue(repo.deleteByIdAndUserId(r2.id(), alice.getId()));
            assertTrue(repo.deleteByIdAndUserId(r3.id(), bob.getId()));
        }
        assertEquals(42, memRepo.save(new NlQuestionRecord(42, 1, "Explicit", "{}", QuestionStatus.SUCCESS, 1L, "m", null, null, null)).id());
    }

    @Test
    void handlesSqlExceptionsAndMissingKeysForNlBiRepos() throws Exception {
        DataSource failingDs = (DataSource) Proxy.newProxyInstance(
                DataSource.class.getClassLoader(),
                new Class<?>[]{DataSource.class},
                (proxy, method, args) -> {
                    if ("getConnection".equals(method.getName())) {
                        throw new SQLException("boom");
                    }
                    return null;
                }
        );

        DatePeriod period = new DatePeriod("Nov", LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30));
        JdbcTransactionAnalyticsRepository failingAnalytics = new JdbcTransactionAnalyticsRepository(failingDs);
        assertThrows(IllegalStateException.class, () -> failingAnalytics.aggregateScalar(1, QueryMetric.SUM, QueryFilters.NONE, period));
        assertThrows(IllegalStateException.class, () -> failingAnalytics.aggregateGrouped(1, QueryMetric.SUM, QueryFilters.NONE, period, GroupBy.CATEGORY));
        assertThrows(IllegalStateException.class, () -> failingAnalytics.findTopTransactions(1, QueryFilters.NONE, period, 5));
        assertThrows(IllegalStateException.class, () -> failingAnalytics.findDistinctCategories(1));

        JdbcNlQuestionRepository failingQuestions = new JdbcNlQuestionRepository(failingDs);
        NlQuestionRecord sample = new NlQuestionRecord(0, 1, "Q", "{}", QuestionStatus.SUCCESS, 10L, "m", null, null, LocalDateTime.now());
        assertThrows(IllegalStateException.class, () -> failingQuestions.save(sample));
        assertThrows(IllegalStateException.class, () -> failingQuestions.findById(1));
        assertThrows(IllegalStateException.class, () -> failingQuestions.findByUserId(1, 10));
        assertThrows(IllegalStateException.class, () -> failingQuestions.updateRating(1, 1, 1, "ok"));
        assertThrows(IllegalStateException.class, () -> failingQuestions.deleteByIdAndUserId(1, 1));
        assertThrows(IllegalStateException.class, failingQuestions::computeAdminStats);

        DataSource emptyKeysDs = mock(DataSource.class);
        Connection conn = mock(Connection.class);
        PreparedStatement ps = mock(PreparedStatement.class);
        ResultSet emptyKeys = mock(ResultSet.class);
        when(emptyKeysDs.getConnection()).thenReturn(conn);
        when(conn.prepareStatement(anyString(), anyInt())).thenReturn(ps);
        when(ps.getGeneratedKeys()).thenReturn(emptyKeys);
        when(emptyKeys.next()).thenReturn(false);

        assertThrows(IllegalStateException.class, () -> new JdbcNlQuestionRepository(emptyKeysDs).save(sample));
    }

    private static void seedBoth(
            ITransactionRepository r1,
            ITransactionRepository r2,
            int userId,
            String desc,
            long amount,
            TransactionType type,
            String category,
            LocalDateTime createdAt
    ) {
        r1.save(new Transaction(0, userId, desc, amount, type, category, null, createdAt));
        r2.save(new Transaction(0, userId, desc, amount, type, category, null, createdAt));
    }
}
