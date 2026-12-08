package org.delcom.proyek;

import org.delcom.proyek.adapter.ai.InMemoryBiPlanner;
import org.delcom.proyek.adapter.ai.QueryPlanJsonCodec;
import org.delcom.proyek.adapter.presenter.BiAnswerPresenter;
import org.delcom.proyek.adapter.presenter.FinancePresenter;
import org.delcom.proyek.adapter.repository.InMemoryNlQuestionRepository;
import org.delcom.proyek.adapter.repository.InMemoryTransactionAnalyticsRepository;
import org.delcom.proyek.adapter.repository.JdbcPinnedInsightRepository;
import org.delcom.proyek.adapter.repository.JdbcUserRepository;
import org.delcom.proyek.adapter.repository.SchemaInitializer;
import org.delcom.proyek.adapter.repository.TransactionRepository;
import org.delcom.proyek.domain.entity.ChartType;
import org.delcom.proyek.domain.entity.ExecutiveInsight;
import org.delcom.proyek.domain.entity.GroupBy;
import org.delcom.proyek.domain.entity.PinnedInsight;
import org.delcom.proyek.domain.entity.PinnedInsightCard;
import org.delcom.proyek.domain.entity.QueryFilters;
import org.delcom.proyek.domain.entity.QueryIntent;
import org.delcom.proyek.domain.entity.QueryMetric;
import org.delcom.proyek.domain.entity.QueryPlan;
import org.delcom.proyek.domain.entity.QuestionStatus;
import org.delcom.proyek.domain.entity.Role;
import org.delcom.proyek.domain.entity.Transaction;
import org.delcom.proyek.domain.entity.TransactionType;
import org.delcom.proyek.domain.entity.User;
import org.delcom.proyek.domain.exception.EntityNotFoundException;
import org.delcom.proyek.domain.exception.ValidationException;
import org.delcom.proyek.usecase.BiRateLimiter;
import org.delcom.proyek.usecase.NlBiUseCase;
import org.delcom.proyek.usecase.PinnedInsightUseCase;
import org.delcom.proyek.usecase.QueryPlanValidator;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.Test;

import javax.sql.DataSource;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PinnedInsightTest {

    private static final Clock FIXED_CLOCK = Clock.fixed(
            Instant.parse("2026-11-30T03:00:00Z"),
            ZoneId.of("Asia/Jakarta")
    );

    private DataSource createH2(String name) {
        JdbcDataSource ds = new JdbcDataSource();
        ds.setURL("jdbc:h2:mem:" + name + ";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1");
        ds.setUser("sa");
        ds.setPassword("");
        SchemaInitializer.initialize(ds);
        return ds;
    }

    @Test
    void jdbcRepositoryAndUseCaseManageLiveDashboardInsights() throws Exception {
        DataSource ds = createH2("pinned_insights_h2");
        JdbcUserRepository userRepo = new JdbcUserRepository(ds);
        User alice = userRepo.create("alice", "h1", "Alice", Role.USER);
        User bob = userRepo.create("bob", "h2", "Bob", Role.USER);

        TransactionRepository txRepo = new TransactionRepository();
        txRepo.save(new Transaction(0, alice.getId(), "Kopi", 25_000L, TransactionType.EXPENSE, "Makanan", null,
                LocalDateTime.of(2026, 11, 10, 10, 0)));

        JdbcPinnedInsightRepository pinnedRepo = new JdbcPinnedInsightRepository(ds);
        NlBiUseCase nlBiUseCase = new NlBiUseCase(
                new InMemoryBiPlanner(),
                new QueryPlanValidator(),
                new InMemoryTransactionAnalyticsRepository(txRepo),
                new InMemoryNlQuestionRepository(),
                new BiAnswerPresenter(new FinancePresenter()),
                new BiRateLimiter(50, FIXED_CLOCK),
                FIXED_CLOCK
        );
        PinnedInsightUseCase useCase = new PinnedInsightUseCase(
                pinnedRepo,
                nlBiUseCase,
                new QueryPlanValidator(),
                FIXED_CLOCK
        );

        var queryRes = nlBiUseCase.ask(alice.getId(), "Pengeluaran per kategori bulan ini");
        PinnedInsight saved = useCase.pin(alice.getId(), "  Pengeluaran Kategori  ", "Pengeluaran per kategori bulan ini", queryRes.planJson());
        assertTrue(saved.id() > 0);
        assertEquals("Pengeluaran Kategori", saved.title());

        // Null createdAt fallback in repository + long title/question truncation
        PinnedInsight manualNullDate = pinnedRepo.save(new PinnedInsight(
                0, alice.getId(), "T", "Q", "{bad json", null
        ));
        assertNotNull(manualNullDate.createdAt());

        PinnedInsight truncated = useCase.pin(
                alice.getId(),
                "a".repeat(250),
                "b".repeat(550),
                queryRes.planJson()
        );
        assertEquals(200, truncated.title().length());
        assertEquals(500, truncated.question().length());

        // loadLiveDashboard re-executes valid cards and skips corrupted ones
        List<PinnedInsightCard> cards = useCase.loadLiveDashboard(alice.getId());
        assertEquals(2, cards.size());
        assertEquals(QuestionStatus.SUCCESS, cards.getFirst().result().status());
        assertTrue(useCase.loadLiveDashboard(bob.getId()).isEmpty());

        // Validation guards on pin, load, unpin
        assertThrows(ValidationException.class, () -> useCase.pin(0, "T", "Q", queryRes.planJson()));
        assertThrows(ValidationException.class, () -> useCase.pin(alice.getId(), null, "Q", queryRes.planJson()));
        assertThrows(ValidationException.class, () -> useCase.pin(alice.getId(), "   ", "Q", queryRes.planJson()));
        assertThrows(ValidationException.class, () -> useCase.pin(alice.getId(), "T", null, queryRes.planJson()));
        assertThrows(ValidationException.class, () -> useCase.pin(alice.getId(), "T", "  ", queryRes.planJson()));
        assertThrows(ValidationException.class, () -> useCase.loadLiveDashboard(0));
        assertThrows(ValidationException.class, () -> useCase.unpin(0, saved.id()));
        assertThrows(ValidationException.class, () -> useCase.unpin(alice.getId(), 0));
        assertThrows(EntityNotFoundException.class, () -> useCase.unpin(bob.getId(), saved.id()));

        String clarifyJson = QueryPlanJsonCodec.toJson(new QueryPlan(
                QueryIntent.CLARIFY, QueryMetric.SUM, QueryFilters.NONE, List.of(), GroupBy.NONE, null, ChartType.NUMBER, "?", List.of("a")
        ));
        String outOfScopeJson = QueryPlanJsonCodec.toJson(new QueryPlan(
                QueryIntent.OUT_OF_SCOPE, QueryMetric.SUM, QueryFilters.NONE, List.of(), GroupBy.NONE, null, ChartType.NUMBER, "No", List.of()
        ));
        assertThrows(ValidationException.class, () -> useCase.pin(alice.getId(), "T", "Q", clarifyJson));
        assertThrows(ValidationException.class, () -> useCase.pin(alice.getId(), "T", "Q", outOfScopeJson));

        useCase.unpin(alice.getId(), saved.id());
        useCase.unpin(alice.getId(), manualNullDate.id());
        useCase.unpin(alice.getId(), truncated.id());
        assertFalse(pinnedRepo.deleteByIdAndUserId(saved.id(), alice.getId()));
        assertTrue(useCase.loadLiveDashboard(alice.getId()).isEmpty());

        ExecutiveInsight ei = new ExecutiveInsight("L", "V", "D", "positive", "Q");
        assertEquals("L", ei.label());
    }

    @Test
    void handlesSqlExceptionsAndMissingGeneratedKeys() throws Exception {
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
        JdbcPinnedInsightRepository failingRepo = new JdbcPinnedInsightRepository(failingDs);
        PinnedInsight sample = new PinnedInsight(0, 1, "T", "Q", "{}", LocalDateTime.now());
        assertThrows(IllegalStateException.class, () -> failingRepo.save(sample));
        assertThrows(IllegalStateException.class, () -> failingRepo.findByUserId(1));
        assertThrows(IllegalStateException.class, () -> failingRepo.deleteByIdAndUserId(1, 1));

        DataSource emptyKeysDs = mock(DataSource.class);
        Connection conn = mock(Connection.class);
        PreparedStatement ps = mock(PreparedStatement.class);
        ResultSet emptyKeys = mock(ResultSet.class);
        when(emptyKeysDs.getConnection()).thenReturn(conn);
        when(conn.prepareStatement(anyString(), anyInt())).thenReturn(ps);
        when(ps.getGeneratedKeys()).thenReturn(emptyKeys);
        when(emptyKeys.next()).thenReturn(false);

        assertThrows(IllegalStateException.class, () -> new JdbcPinnedInsightRepository(emptyKeysDs).save(sample));
    }
}
