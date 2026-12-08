package org.delcom.proyek;

import org.delcom.proyek.adapter.ai.InMemoryBiPlanner;
import org.delcom.proyek.adapter.presenter.BiAnswerPresenter;
import org.delcom.proyek.adapter.presenter.FinancePresenter;
import org.delcom.proyek.adapter.repository.InMemoryNlQuestionRepository;
import org.delcom.proyek.adapter.repository.InMemoryTransactionAnalyticsRepository;
import org.delcom.proyek.adapter.repository.TransactionRepository;
import org.delcom.proyek.domain.entity.BiConversationTurn;
import org.delcom.proyek.domain.entity.ExecutiveInsight;
import org.delcom.proyek.domain.entity.NlBiAdminStats;
import org.delcom.proyek.domain.entity.NlQuestionRecord;
import org.delcom.proyek.domain.entity.QueryIntent;
import org.delcom.proyek.domain.entity.QueryResult;
import org.delcom.proyek.domain.entity.QuestionStatus;
import org.delcom.proyek.domain.entity.Role;
import org.delcom.proyek.domain.entity.Transaction;
import org.delcom.proyek.domain.entity.TransactionType;
import org.delcom.proyek.domain.entity.User;
import org.delcom.proyek.domain.exception.DomainException;
import org.delcom.proyek.domain.exception.EntityNotFoundException;
import org.delcom.proyek.domain.exception.ValidationException;
import org.delcom.proyek.domain.repository.IBiPlannerService;
import org.delcom.proyek.usecase.BiRateLimiter;
import org.delcom.proyek.usecase.NlBiUseCase;
import org.delcom.proyek.usecase.QueryPlanValidator;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NlBiUseCaseTest {

    private static final Clock FIXED_CLOCK = Clock.fixed(
            Instant.parse("2026-11-30T03:00:00Z"),
            ZoneId.of("Asia/Jakarta")
    );

    @Test
    void executesAllIntentsCachesPlansAndHandlesHistoryAndFeedback() throws Exception {
        TransactionRepository txRepo = new TransactionRepository();
        txRepo.save(new Transaction(0, 1, "Makan Siang", 40_000L, TransactionType.EXPENSE, "Makanan", null, LocalDateTime.of(2026, 11, 15, 12, 0)));
        txRepo.save(new Transaction(0, 1, "Makan Malam", 60_000L, TransactionType.EXPENSE, "Makanan", null, LocalDateTime.of(2026, 11, 20, 19, 0)));
        txRepo.save(new Transaction(0, 1, "Transport", 25_000L, TransactionType.EXPENSE, "Transport", null, LocalDateTime.of(2026, 10, 10, 8, 0)));
        txRepo.save(new Transaction(0, 1, "Gaji", 5_000_000L, TransactionType.INCOME, "Gaji", null, LocalDateTime.of(2026, 11, 1, 9, 0)));

        AtomicInteger plannerCalls = new AtomicInteger();
        InMemoryBiPlanner delegate = new InMemoryBiPlanner();
        IBiPlannerService countingPlanner = ctx -> {
            plannerCalls.incrementAndGet();
            return delegate.planQuestion(ctx);
        };

        InMemoryNlQuestionRepository questionRepo = new InMemoryNlQuestionRepository();
        NlBiUseCase useCase = new NlBiUseCase(
                countingPlanner,
                new QueryPlanValidator(),
                new InMemoryTransactionAnalyticsRepository(txRepo),
                questionRepo,
                new BiAnswerPresenter(new FinancePresenter()),
                new BiRateLimiter(50, FIXED_CLOCK),
                FIXED_CLOCK
        );

        // Input guards
        assertThrows(ValidationException.class, () -> useCase.ask(0, "Total?"));
        assertThrows(ValidationException.class, () -> useCase.ask(1, null));
        assertThrows(ValidationException.class, () -> useCase.ask(1, "   "));
        assertThrows(ValidationException.class, () -> useCase.ask(1, "a".repeat(501)));

        // Aggregate scalar + plan caching vs fresh SQL execution + null history
        QueryResult r1 = useCase.ask(1, "Berapa total pengeluaran makanan bulan ini?", null);
        assertEquals(QuestionStatus.SUCCESS, r1.status());
        assertEquals(100_000.0, r1.scalarValue());
        assertEquals(1, plannerCalls.get());

        // Add another transaction and ask identical question -> planner NOT called again, but SQL returns updated total
        txRepo.save(new Transaction(0, 1, "Snack", 15_000L, TransactionType.EXPENSE, "Makanan", null, LocalDateTime.of(2026, 11, 25, 15, 0)));
        QueryResult r1Cached = useCase.ask(1, "Berapa total pengeluaran makanan bulan ini?");
        assertEquals(1, plannerCalls.get());
        assertEquals(115_000.0, r1Cached.scalarValue());

        // Compare periods (both normal and zero-previous branch)
        QueryResult cmp = useCase.ask(1, "Bandingkan pengeluaran bulan ini dengan bulan lalu");
        assertEquals(QuestionStatus.SUCCESS, cmp.status());
        assertEquals(90_000.0, cmp.comparison().difference());

        QueryResult cmpZeroPrev = useCase.ask(1, "Bandingkan pengeluaran makanan bulan ini dengan bulan lalu");
        assertNull(cmpZeroPrev.comparison().percentageChange());

        // Top N, Grouped, Trend, Clarify, Out of scope, Empty
        assertEquals(QuestionStatus.SUCCESS, useCase.ask(1, "2 pengeluaran terbesar bulan ini apa saja?").status());
        assertEquals(QuestionStatus.SUCCESS, useCase.ask(1, "Pengeluaran per kategori bulan ini").status());
        assertEquals(QuestionStatus.SUCCESS, useCase.ask(1, "Tren pengeluaran bulanan").status());
        assertEquals(QuestionStatus.CLARIFY, useCase.ask(1, "pengeluaran").status());
        assertEquals(QuestionStatus.OUT_OF_SCOPE, useCase.ask(1, "hapus transaksi bulan ini").status());
        assertEquals(QuestionStatus.EMPTY, useCase.ask(1, "Total pengeluaran kesehatan bulan ini").status());
        assertEquals(QuestionStatus.EMPTY, useCase.ask(1, "Bandingkan pengeluaran hiburan bulan ini dan bulan lalu").status());
        assertEquals(QuestionStatus.EMPTY, useCase.ask(1, "5 pengeluaran terbesar hiburan bulan ini apa saja?").status());
        assertEquals(QuestionStatus.EMPTY, useCase.ask(1, "Tren pengeluaran hiburan bulanan").status());
        assertEquals(QuestionStatus.EMPTY, useCase.ask(1, "Pengeluaran hiburan per kategori bulan ini").status());

        // Follow-up conversation history
        QueryResult followUp = useCase.ask(
                1,
                "bandingkan dengan bulan lalu",
                List.of(new BiConversationTurn("Total pengeluaran makanan bulan ini?", r1.plan()))
        );
        assertEquals(QueryIntent.COMPARE_PERIODS, followUp.plan().intent());

        // Suggestions (including user with only default category)
        txRepo.save(new Transaction(0, 77, "Lain", 10_000L, TransactionType.EXPENSE, null, null, LocalDateTime.of(2026, 11, 1, 9, 0)));
        List<String> suggestions = useCase.suggestExampleQuestions(1);
        assertEquals(5, suggestions.size());
        assertEquals(5, useCase.suggestExampleQuestions(77).size());
        assertEquals(5, useCase.suggestExampleQuestions(99).size());
        assertThrows(ValidationException.class, () -> useCase.suggestExampleQuestions(0));

        // History & feedback
        List<NlQuestionRecord> history = useCase.listHistory(1);
        assertFalse(history.isEmpty());
        assertThrows(ValidationException.class, () -> useCase.listHistory(0));

        useCase.submitFeedback(1, r1.questionId(), 1, "Sangat akurat");
        useCase.submitFeedback(1, r1.questionId(), -1, "a".repeat(600));
        useCase.submitFeedback(1, r1.questionId(), 1, "  ");
        assertThrows(ValidationException.class, () -> useCase.submitFeedback(0, r1.questionId(), 1, null));
        assertThrows(ValidationException.class, () -> useCase.submitFeedback(1, 0, 1, null));
        assertThrows(ValidationException.class, () -> useCase.submitFeedback(1, r1.questionId(), 0, null));
        assertThrows(EntityNotFoundException.class, () -> useCase.submitFeedback(2, r1.questionId(), 1, null));

        assertThrows(ValidationException.class, () -> useCase.deleteHistoryItem(0, r1.questionId()));
        assertThrows(ValidationException.class, () -> useCase.deleteHistoryItem(1, 0));
        assertThrows(EntityNotFoundException.class, () -> useCase.deleteHistoryItem(2, r1.questionId()));
        useCase.deleteHistoryItem(1, r1.questionId());

        // Admin stats
        User admin = new User(10, "admin", "h", "Admin", Role.ADMIN, null);
        User regularUser = new User(1, "user", "h", "User", Role.USER, null);
        assertThrows(ValidationException.class, () -> useCase.getAdminStats(null));
        assertThrows(ValidationException.class, () -> useCase.getAdminStats(regularUser));
        NlBiAdminStats adminStats = useCase.getAdminStats(admin);
        assertTrue(adminStats.totalQuestions() > 0);
    }

    @Test
    void recordsFailedQuestionsWhenPlannerErrorsOrReturnsInvalidPlan() {
        InMemoryNlQuestionRepository questionRepo = new InMemoryNlQuestionRepository();
        IBiPlannerService failingPlanner = ctx -> {
            throw new DomainException("LLM timeout");
        };
        NlBiUseCase useCase = new NlBiUseCase(
                failingPlanner,
                new QueryPlanValidator(),
                new InMemoryTransactionAnalyticsRepository(new TransactionRepository()),
                questionRepo,
                new BiAnswerPresenter(new FinancePresenter()),
                new BiRateLimiter(10, FIXED_CLOCK),
                FIXED_CLOCK
        );

        assertThrows(DomainException.class, () -> useCase.ask(1, "Total pengeluaran?"));
        List<NlQuestionRecord> history = questionRepo.findByUserId(1, 10);
        assertEquals(1, history.size());
        assertEquals(QuestionStatus.FAILED, history.getFirst().status());

        IBiPlannerService invalidPlanPlanner = ctx -> new org.delcom.proyek.domain.entity.BiPlanResponse(
                new org.delcom.proyek.domain.entity.QueryPlan(
                        QueryIntent.TOP_N,
                        org.delcom.proyek.domain.entity.QueryMetric.MAX,
                        null,
                        List.of(),
                        null,
                        null,
                        null,
                        null,
                        null
                ),
                "{}",
                "bad-model"
        );
        NlBiUseCase invalidPlanUseCase = new NlBiUseCase(
                invalidPlanPlanner,
                new QueryPlanValidator(),
                new InMemoryTransactionAnalyticsRepository(new TransactionRepository()),
                questionRepo,
                new BiAnswerPresenter(new FinancePresenter()),
                new BiRateLimiter(10, FIXED_CLOCK),
                FIXED_CLOCK
        );
        assertThrows(ValidationException.class, () -> invalidPlanUseCase.ask(1, "Top?"));
    }

    @Test
    void executesSavedPlanAndComputesExecutiveInsightsAcrossAllDeltaTones() throws Exception {
        TransactionRepository txRepo = new TransactionRepository();
        // User 10: higher income (+100%, positive), higher expense (+100%, negative), top category Makanan
        txRepo.save(new Transaction(0, 10, "Gaji Okt", 2_000_000L, TransactionType.INCOME, "Gaji", null, LocalDateTime.of(2026, 10, 5, 9, 0)));
        txRepo.save(new Transaction(0, 10, "Gaji Nov", 4_000_000L, TransactionType.INCOME, "Gaji", null, LocalDateTime.of(2026, 11, 5, 9, 0)));
        txRepo.save(new Transaction(0, 10, "Makan Okt", 100_000L, TransactionType.EXPENSE, "Makanan", null, LocalDateTime.of(2026, 10, 10, 12, 0)));
        txRepo.save(new Transaction(0, 10, "Makan Nov", 200_000L, TransactionType.EXPENSE, "Makanan", null, LocalDateTime.of(2026, 11, 10, 12, 0)));

        // User 11: lower income (-50%, negative), lower expense (-50%, positive)
        txRepo.save(new Transaction(0, 11, "Omzet Okt", 2_000_000L, TransactionType.INCOME, "Bisnis", null, LocalDateTime.of(2026, 10, 5, 9, 0)));
        txRepo.save(new Transaction(0, 11, "Omzet Nov", 1_000_000L, TransactionType.INCOME, "Bisnis", null, LocalDateTime.of(2026, 11, 5, 9, 0)));
        txRepo.save(new Transaction(0, 11, "Biaya Okt", 200_000L, TransactionType.EXPENSE, "Transport", null, LocalDateTime.of(2026, 10, 10, 12, 0)));
        txRepo.save(new Transaction(0, 11, "Biaya Nov", 100_000L, TransactionType.EXPENSE, "Transport", null, LocalDateTime.of(2026, 11, 10, 12, 0)));

        // User 12: flat income & expense (0.0% -> neutral)
        txRepo.save(new Transaction(0, 12, "Gaji Okt", 1_000_000L, TransactionType.INCOME, "Gaji", null, LocalDateTime.of(2026, 10, 5, 9, 0)));
        txRepo.save(new Transaction(0, 12, "Gaji Nov", 1_000_000L, TransactionType.INCOME, "Gaji", null, LocalDateTime.of(2026, 11, 5, 9, 0)));
        txRepo.save(new Transaction(0, 12, "Biaya Okt", 50_000L, TransactionType.EXPENSE, "Tagihan", null, LocalDateTime.of(2026, 10, 10, 12, 0)));
        txRepo.save(new Transaction(0, 12, "Biaya Nov", 50_000L, TransactionType.EXPENSE, "Tagihan", null, LocalDateTime.of(2026, 11, 10, 12, 0)));

        NlBiUseCase useCase = new NlBiUseCase(
                new InMemoryBiPlanner(),
                new QueryPlanValidator(),
                new InMemoryTransactionAnalyticsRepository(txRepo),
                new InMemoryNlQuestionRepository(),
                new BiAnswerPresenter(new FinancePresenter()),
                new BiRateLimiter(50, FIXED_CLOCK),
                FIXED_CLOCK
        );

        QueryResult asked = useCase.ask(10, "Pengeluaran per kategori bulan ini");
        QueryResult reExecuted = useCase.executeSavedPlan(10, "Pengeluaran per kategori", asked.planJson());
        assertEquals(0, reExecuted.questionId());
        assertEquals("pinned-live", reExecuted.modelName());
        assertEquals(QuestionStatus.SUCCESS, reExecuted.status());
        assertThrows(ValidationException.class, () -> useCase.executeSavedPlan(0, "Q", asked.planJson()));
        assertThrows(DomainException.class, () -> useCase.executeSavedPlan(10, "Q", "{bad"));

        assertThrows(ValidationException.class, () -> useCase.computeExecutiveInsights(0));

        List<ExecutiveInsight> emptyInsights = useCase.computeExecutiveInsights(999);
        assertEquals(3, emptyInsights.size());
        assertEquals("neutral", emptyInsights.get(0).tone());
        assertEquals("Belum ada data", emptyInsights.get(2).value());

        List<ExecutiveInsight> upInsights = useCase.computeExecutiveInsights(10);
        assertEquals("positive", upInsights.get(0).tone());
        assertEquals("negative", upInsights.get(1).tone());
        assertEquals("Makanan", upInsights.get(2).value());

        List<ExecutiveInsight> downInsights = useCase.computeExecutiveInsights(11);
        assertEquals("negative", downInsights.get(0).tone());
        assertEquals("positive", downInsights.get(1).tone());

        List<ExecutiveInsight> flatInsights = useCase.computeExecutiveInsights(12);
        assertEquals("neutral", flatInsights.get(0).tone());
        assertEquals("neutral", flatInsights.get(1).tone());
    }

    private static void assertFalse(boolean condition) {
        org.junit.jupiter.api.Assertions.assertFalse(condition);
    }
}
