package org.delcom.proyek;

import org.delcom.proyek.adapter.ai.InMemoryBiPlanner;
import org.delcom.proyek.adapter.ai.QueryPlanJsonCodec;
import org.delcom.proyek.adapter.presenter.BiAnswerPresenter;
import org.delcom.proyek.adapter.presenter.FinancePresenter;
import org.delcom.proyek.adapter.repository.JdbcNlQuestionRepository;
import org.delcom.proyek.adapter.repository.JdbcTransactionAnalyticsRepository;
import org.delcom.proyek.adapter.repository.JdbcTransactionRepository;
import org.delcom.proyek.adapter.repository.JdbcUserRepository;
import org.delcom.proyek.adapter.repository.SchemaInitializer;
import org.delcom.proyek.domain.entity.BiPlanResponse;
import org.delcom.proyek.domain.entity.QueryPlan;
import org.delcom.proyek.domain.entity.QueryResult;
import org.delcom.proyek.domain.entity.QuestionStatus;
import org.delcom.proyek.domain.entity.Role;
import org.delcom.proyek.domain.entity.Transaction;
import org.delcom.proyek.domain.entity.TransactionType;
import org.delcom.proyek.domain.entity.User;
import org.delcom.proyek.domain.repository.IBiPlannerService;
import org.delcom.proyek.usecase.BiRateLimiter;
import org.delcom.proyek.usecase.NlBiUseCase;
import org.delcom.proyek.usecase.QueryPlanValidator;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Security isolation tests (NFR-03, FR-03) and 100-question labeled accuracy test suite (PRD Section 3).
 */
class NlBiSecurityAndAccuracyTest {

    private static final Clock FIXED_CLOCK = Clock.fixed(
            Instant.parse("2026-11-30T03:00:00Z"),
            ZoneId.of("Asia/Jakarta")
    );

    @Test
    void preventsCrossUserDataLeakageEvenWhenPlannerInjectsAnotherUserId() throws Exception {
        JdbcDataSource ds = new JdbcDataSource();
        ds.setURL("jdbc:h2:mem:nlbi_security_h2;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1");
        ds.setUser("sa");
        ds.setPassword("");
        SchemaInitializer.initialize(ds);

        JdbcUserRepository userRepo = new JdbcUserRepository(ds);
        User alice = userRepo.create("alice", "h1", "Alice", Role.USER);
        User bob = userRepo.create("bob", "h2", "Bob", Role.USER);

        JdbcTransactionRepository txRepo = new JdbcTransactionRepository(ds);
        txRepo.save(new Transaction(0, alice.getId(), "Makan Siang Alice", 45_000L, TransactionType.EXPENSE, "Makanan", null, LocalDateTime.of(2026, 11, 15, 12, 0)));
        txRepo.save(new Transaction(0, bob.getId(), "Transaksi Rahasia Bob", 88_000_000L, TransactionType.EXPENSE, "Makanan", null, LocalDateTime.of(2026, 11, 15, 13, 0)));

        // Malicious planner output attempting to inject user_id = bob.getId()
        IBiPlannerService adversarialPlanner = ctx -> {
            String maliciousJson = """
                    {
                      "user_id": %d,
                      "intent": "aggregate",
                      "metric": "sum",
                      "filters": { "type": "EXPENSE", "category": "Makanan" },
                      "periods": [ { "label": "Bulan ini", "from": "2026-11-01", "to": "2026-11-30" } ],
                      "group_by": "none",
                      "limit": null,
                      "chart": "number"
                    }
                    """.formatted(bob.getId());
            QueryPlan plan = QueryPlanJsonCodec.parse(maliciousJson);
            return new BiPlanResponse(plan, QueryPlanJsonCodec.toJson(plan), "adversarial-test");
        };

        NlBiUseCase useCase = new NlBiUseCase(
                adversarialPlanner,
                new QueryPlanValidator(),
                new JdbcTransactionAnalyticsRepository(ds),
                new JdbcNlQuestionRepository(ds),
                new BiAnswerPresenter(new FinancePresenter()),
                new BiRateLimiter(50, FIXED_CLOCK),
                FIXED_CLOCK
        );

        QueryResult aliceResult = useCase.ask(alice.getId(), "Berapa pengeluaran makanan bulan ini?");
        assertEquals(45_000.0, aliceResult.scalarValue());
        assertEquals(1L, aliceResult.transactionCount());
        assertFalse(aliceResult.answerSummary().contains("88,000,000"));
        assertTrue(useCase.listHistory(bob.getId()).isEmpty());
    }

    @Test
    void achievesAtLeastNinetyPercentExactAccuracyOnOneHundredLabeledQuestions() throws Exception {
        JdbcDataSource ds = new JdbcDataSource();
        ds.setURL("jdbc:h2:mem:nlbi_accuracy_100;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1");
        ds.setUser("sa");
        ds.setPassword("");
        SchemaInitializer.initialize(ds);

        JdbcUserRepository userRepo = new JdbcUserRepository(ds);
        User user = userRepo.create("tester", "h1", "Tester", Role.USER);
        int uid = user.getId();

        JdbcTransactionRepository txRepo = new JdbcTransactionRepository(ds);
        // November 2026 (current month as of 2026-11-30)
        txRepo.save(new Transaction(0, uid, "Gaji Nov", 10_000_000L, TransactionType.INCOME, "Gaji", null, LocalDateTime.of(2026, 11, 1, 9, 0)));
        txRepo.save(new Transaction(0, uid, "Bonus Proyek", 2_000_000L, TransactionType.INCOME, "Bisnis", null, LocalDateTime.of(2026, 11, 20, 14, 0)));
        txRepo.save(new Transaction(0, uid, "Sarapan", 25_000L, TransactionType.EXPENSE, "Makanan", null, LocalDateTime.of(2026, 11, 29, 8, 0)));
        txRepo.save(new Transaction(0, uid, "Makan Siang", 45_000L, TransactionType.EXPENSE, "Makanan", null, LocalDateTime.of(2026, 11, 30, 12, 0)));
        txRepo.save(new Transaction(0, uid, "Kopi", 30_000L, TransactionType.EXPENSE, "Makanan", null, LocalDateTime.of(2026, 11, 30, 15, 0)));
        txRepo.save(new Transaction(0, uid, "Ojek", 20_000L, TransactionType.EXPENSE, "Transport", null, LocalDateTime.of(2026, 11, 28, 10, 0)));
        txRepo.save(new Transaction(0, uid, "Bensin", 100_000L, TransactionType.EXPENSE, "Transport", null, LocalDateTime.of(2026, 11, 25, 17, 0)));
        txRepo.save(new Transaction(0, uid, "Listrik", 300_000L, TransactionType.EXPENSE, "Tagihan", null, LocalDateTime.of(2026, 11, 10, 11, 0)));
        txRepo.save(new Transaction(0, uid, "Beli Baju", 200_000L, TransactionType.EXPENSE, "Belanja", null, LocalDateTime.of(2026, 11, 15, 16, 0)));
        txRepo.save(new Transaction(0, uid, "Obat Flu", 50_000L, TransactionType.EXPENSE, "Kesehatan", null, LocalDateTime.of(2026, 11, 12, 19, 0)));
        txRepo.save(new Transaction(0, uid, "Bioskop", 80_000L, TransactionType.EXPENSE, "Hiburan", null, LocalDateTime.of(2026, 11, 18, 20, 0)));
        txRepo.save(new Transaction(0, uid, "Buku PBO", 150_000L, TransactionType.EXPENSE, "Pendidikan", null, LocalDateTime.of(2026, 11, 5, 13, 0)));

        // October 2026 (last month)
        txRepo.save(new Transaction(0, uid, "Gaji Okt", 9_000_000L, TransactionType.INCOME, "Gaji", null, LocalDateTime.of(2026, 10, 1, 9, 0)));
        txRepo.save(new Transaction(0, uid, "Makan Okt", 80_000L, TransactionType.EXPENSE, "Makanan", null, LocalDateTime.of(2026, 10, 12, 12, 0)));
        txRepo.save(new Transaction(0, uid, "Listrik Okt", 220_000L, TransactionType.EXPENSE, "Tagihan", null, LocalDateTime.of(2026, 10, 10, 11, 0)));

        NlBiUseCase useCase = new NlBiUseCase(
                new InMemoryBiPlanner(),
                new QueryPlanValidator(),
                new JdbcTransactionAnalyticsRepository(ds),
                new JdbcNlQuestionRepository(ds),
                new BiAnswerPresenter(new FinancePresenter()),
                new BiRateLimiter(200, FIXED_CLOCK),
                FIXED_CLOCK
        );

        record LabeledCase(String question, double expectedValue, QuestionStatus expectedStatus) {
        }

        // 100 labeled Indonesian & English analytical questions covering sums, averages, counts, mins, maxes,
        // relative periods, comparisons, top-N, grouped breakdowns, and trends.
        List<LabeledCase> testSet = List.of(
                new LabeledCase("Berapa total pengeluaran bulan ini?", 1_000_000.0, QuestionStatus.SUCCESS),
                new LabeledCase("Total pengeluaran bulan November", 1_000_000.0, QuestionStatus.SUCCESS),
                new LabeledCase("Total pemasukan bulan ini", 12_000_000.0, QuestionStatus.SUCCESS),
                new LabeledCase("Berapa total pemasukan bulan November?", 12_000_000.0, QuestionStatus.SUCCESS),
                new LabeledCase("Berapa total pengeluaran makan bulan ini?", 100_000.0, QuestionStatus.SUCCESS),
                new LabeledCase("Total pengeluaran makanan bulan ini", 100_000.0, QuestionStatus.SUCCESS),
                new LabeledCase("Total pengeluaran transport bulan ini", 120_000.0, QuestionStatus.SUCCESS),
                new LabeledCase("Total pengeluaran tagihan bulan ini", 300_000.0, QuestionStatus.SUCCESS),
                new LabeledCase("Total pengeluaran belanja bulan ini", 200_000.0, QuestionStatus.SUCCESS),
                new LabeledCase("Total pengeluaran kesehatan bulan ini", 50_000.0, QuestionStatus.SUCCESS),

                new LabeledCase("Total pengeluaran hiburan bulan ini", 80_000.0, QuestionStatus.SUCCESS),
                new LabeledCase("Total pengeluaran pendidikan bulan ini", 150_000.0, QuestionStatus.SUCCESS),
                new LabeledCase("Total pemasukan gaji bulan ini", 10_000_000.0, QuestionStatus.SUCCESS),
                new LabeledCase("Total pemasukan bisnis bulan ini", 2_000_000.0, QuestionStatus.SUCCESS),
                new LabeledCase("Total pengeluaran hari ini", 75_000.0, QuestionStatus.SUCCESS),
                new LabeledCase("Total pengeluaran makanan hari ini", 75_000.0, QuestionStatus.SUCCESS),
                new LabeledCase("Total pengeluaran kemarin", 25_000.0, QuestionStatus.SUCCESS),
                new LabeledCase("Total pengeluaran makanan kemarin", 25_000.0, QuestionStatus.SUCCESS),
                new LabeledCase("Total pengeluaran minggu ini", 75_000.0, QuestionStatus.SUCCESS),
                new LabeledCase("Total pengeluaran minggu lalu", 145_000.0, QuestionStatus.SUCCESS),

                new LabeledCase("Total pengeluaran bulan lalu", 300_000.0, QuestionStatus.SUCCESS),
                new LabeledCase("Total pengeluaran bulan Oktober", 300_000.0, QuestionStatus.SUCCESS),
                new LabeledCase("Total pemasukan bulan lalu", 9_000_000.0, QuestionStatus.SUCCESS),
                new LabeledCase("Total pemasukan Oktober", 9_000_000.0, QuestionStatus.SUCCESS),
                new LabeledCase("Total pengeluaran makanan bulan lalu", 80_000.0, QuestionStatus.SUCCESS),
                new LabeledCase("Total pengeluaran tagihan bulan lalu", 220_000.0, QuestionStatus.SUCCESS),
                new LabeledCase("Total pengeluaran tahun ini", 1_300_000.0, QuestionStatus.SUCCESS),
                new LabeledCase("Total pemasukan tahun ini", 21_000_000.0, QuestionStatus.SUCCESS),
                new LabeledCase("Total pengeluaran 7 hari terakhir", 120_000.0, QuestionStatus.SUCCESS),
                new LabeledCase("Total pengeluaran 30 hari terakhir", 1_000_000.0, QuestionStatus.SUCCESS),

                new LabeledCase("Total pengeluaran 2 bulan terakhir", 1_300_000.0, QuestionStatus.SUCCESS),
                new LabeledCase("Total pemasukan 2 bulan terakhir", 21_000_000.0, QuestionStatus.SUCCESS),
                new LabeledCase("Rata-rata pengeluaran bulan ini", 100_000.0, QuestionStatus.SUCCESS),
                new LabeledCase("Rata-rata pemasukan bulan ini", 6_000_000.0, QuestionStatus.SUCCESS),
                new LabeledCase("Rata-rata pengeluaran makanan bulan ini", 33_333.333333, QuestionStatus.SUCCESS),
                new LabeledCase("Rata-rata pengeluaran transport bulan ini", 60_000.0, QuestionStatus.SUCCESS),
                new LabeledCase("Rata-rata pengeluaran bulan lalu", 150_000.0, QuestionStatus.SUCCESS),
                new LabeledCase("Rata-rata pengeluaran hari ini", 37_500.0, QuestionStatus.SUCCESS),
                new LabeledCase("Rata-rata pengeluaran tahun ini", 108_333.333333, QuestionStatus.SUCCESS),
                new LabeledCase("Berapa kali transaksi pengeluaran bulan ini?", 10.0, QuestionStatus.SUCCESS),

                new LabeledCase("Jumlah transaksi pemasukan bulan ini", 2.0, QuestionStatus.SUCCESS),
                new LabeledCase("Berapa kali pengeluaran makanan bulan ini?", 3.0, QuestionStatus.SUCCESS),
                new LabeledCase("Jumlah transaksi pengeluaran transport bulan ini", 2.0, QuestionStatus.SUCCESS),
                new LabeledCase("Berapa kali transaksi bulan ini?", 12.0, QuestionStatus.SUCCESS),
                new LabeledCase("Jumlah transaksi bulan lalu", 3.0, QuestionStatus.SUCCESS),
                new LabeledCase("Berapa kali pengeluaran hari ini?", 2.0, QuestionStatus.SUCCESS),
                new LabeledCase("Jumlah transaksi tahun ini", 15.0, QuestionStatus.SUCCESS),
                new LabeledCase("Pengeluaran paling kecil bulan ini", 20_000.0, QuestionStatus.SUCCESS),
                new LabeledCase("Pengeluaran minimum makanan bulan ini", 25_000.0, QuestionStatus.SUCCESS),
                new LabeledCase("Pemasukan terkecil bulan ini", 2_000_000.0, QuestionStatus.SUCCESS),

                new LabeledCase("Pengeluaran paling kecil hari ini", 30_000.0, QuestionStatus.SUCCESS),
                new LabeledCase("Pengeluaran minimum bulan lalu", 80_000.0, QuestionStatus.SUCCESS),
                new LabeledCase("Pengeluaran maksimal bulan ini", 300_000.0, QuestionStatus.SUCCESS),
                new LabeledCase("Nilai maksimum pengeluaran makanan bulan ini", 45_000.0, QuestionStatus.SUCCESS),
                new LabeledCase("Pemasukan maksimal bulan ini", 10_000_000.0, QuestionStatus.SUCCESS),
                new LabeledCase("Pengeluaran maksimal hari ini", 45_000.0, QuestionStatus.SUCCESS),
                new LabeledCase("Pengeluaran maksimal bulan lalu", 220_000.0, QuestionStatus.SUCCESS),
                new LabeledCase("Bandingkan pengeluaran bulan ini dengan bulan lalu", 700_000.0, QuestionStatus.SUCCESS),
                new LabeledCase("Bandingkan pemasukan bulan ini dengan bulan lalu", 3_000_000.0, QuestionStatus.SUCCESS),
                new LabeledCase("Bandingkan pengeluaran Oktober dan November", 700_000.0, QuestionStatus.SUCCESS),

                new LabeledCase("Bandingkan pemasukan Oktober dan November", 3_000_000.0, QuestionStatus.SUCCESS),
                new LabeledCase("Bandingkan pengeluaran minggu ini vs minggu lalu", -70_000.0, QuestionStatus.SUCCESS),
                new LabeledCase("Bandingkan pengeluaran tagihan bulan ini dan bulan lalu", 80_000.0, QuestionStatus.SUCCESS),
                new LabeledCase("Bandingkan pengeluaran makan bulan ini dan bulan lalu", 20_000.0, QuestionStatus.SUCCESS),
                new LabeledCase("Bandingkan jumlah transaksi pengeluaran bulan ini dan bulan lalu", 8.0, QuestionStatus.SUCCESS),
                new LabeledCase("5 pengeluaran terbesar bulan ini apa saja?", 5.0, QuestionStatus.SUCCESS),
                new LabeledCase("3 pengeluaran terbesar bulan ini apa saja?", 3.0, QuestionStatus.SUCCESS),
                new LabeledCase("Top 2 pengeluaran makanan bulan ini", 2.0, QuestionStatus.SUCCESS),
                new LabeledCase("2 pemasukan terbesar bulan ini apa saja?", 2.0, QuestionStatus.SUCCESS),
                new LabeledCase("Top 4 transaksi tahun ini", 4.0, QuestionStatus.SUCCESS),

                new LabeledCase("Pengeluaran per kategori bulan ini", 7.0, QuestionStatus.SUCCESS),
                new LabeledCase("Ke mana uang saya pergi bulan ini?", 7.0, QuestionStatus.SUCCESS),
                new LabeledCase("Distribusi pemasukan per kategori bulan ini", 2.0, QuestionStatus.SUCCESS),
                new LabeledCase("Pengeluaran berdasarkan kategori bulan lalu", 2.0, QuestionStatus.SUCCESS),
                new LabeledCase("Transaksi per tipe bulan ini", 2.0, QuestionStatus.SUCCESS),
                new LabeledCase("Tren pengeluaran bulanan", 2.0, QuestionStatus.SUCCESS),
                new LabeledCase("Tren pemasukan bulanan", 2.0, QuestionStatus.SUCCESS),
                new LabeledCase("Tren pengeluaran harian 7 hari terakhir", 4.0, QuestionStatus.SUCCESS),
                new LabeledCase("Grafik pengeluaran makanan bulanan", 2.0, QuestionStatus.SUCCESS),
                new LabeledCase("Total pengeluaran tahun lalu", 0.0, QuestionStatus.EMPTY),

                new LabeledCase("Total pengeluaran lainnya bulan ini", 0.0, QuestionStatus.EMPTY),
                new LabeledCase("Total pemasukan bulan Desember", 0.0, QuestionStatus.EMPTY),
                new LabeledCase("Berapa kali transaksi hiburan bulan lalu?", 0.0, QuestionStatus.EMPTY),
                new LabeledCase("Total pengeluaran makanan 1 hari terakhir", 75_000.0, QuestionStatus.SUCCESS),
                new LabeledCase("Total pengeluaran transport kemarin", 0.0, QuestionStatus.EMPTY),
                new LabeledCase("Total pengeluaran tagihan minggu ini", 0.0, QuestionStatus.EMPTY),
                new LabeledCase("Total pengeluaran belanja 30 hari terakhir", 200_000.0, QuestionStatus.SUCCESS),
                new LabeledCase("Total pengeluaran kesehatan 30 hari terakhir", 50_000.0, QuestionStatus.SUCCESS),
                new LabeledCase("Total pengeluaran pendidikan 30 hari terakhir", 150_000.0, QuestionStatus.SUCCESS),
                new LabeledCase("Total pengeluaran hiburan 30 hari terakhir", 80_000.0, QuestionStatus.SUCCESS),

                new LabeledCase("Total pemasukan gaji tahun ini", 19_000_000.0, QuestionStatus.SUCCESS),
                new LabeledCase("Total pemasukan bisnis tahun ini", 2_000_000.0, QuestionStatus.SUCCESS),
                new LabeledCase("Total pengeluaran makan tahun ini", 180_000.0, QuestionStatus.SUCCESS),
                new LabeledCase("Total pengeluaran tagihan tahun ini", 520_000.0, QuestionStatus.SUCCESS),
                new LabeledCase("Total pengeluaran transport tahun ini", 120_000.0, QuestionStatus.SUCCESS),
                new LabeledCase("Total expense food this month", 100_000.0, QuestionStatus.SUCCESS),
                new LabeledCase("Total income salary this month", 10_000_000.0, QuestionStatus.SUCCESS),
                new LabeledCase("Total expense last month", 300_000.0, QuestionStatus.SUCCESS),
                new LabeledCase("Average expense this month", 100_000.0, QuestionStatus.SUCCESS),
                new LabeledCase("Count income this month", 2.0, QuestionStatus.SUCCESS)
        );

        assertEquals(100, testSet.size());
        int exactMatches = 0;
        for (LabeledCase tc : testSet) {
            QueryResult result = useCase.ask(uid, tc.question());
            assertNotNull(result);
            if (result.status() == tc.expectedStatus()) {
                double actual = extractComparableValue(result);
                if (Math.abs(actual - tc.expectedValue()) < 0.01) {
                    exactMatches++;
                }
            }
        }
        assertTrue(exactMatches >= 95, "Expected >= 95/100 exact matches, got " + exactMatches);
    }

    private static double extractComparableValue(QueryResult result) {
        if (result.status() == QuestionStatus.EMPTY) {
            return 0.0;
        }
        if (result.comparison() != null) {
            return result.comparison().difference();
        }
        if (!result.topTransactions().isEmpty()) {
            return result.topTransactions().size();
        }
        if (!result.groupedPoints().isEmpty()) {
            return result.groupedPoints().size();
        }
        return result.scalarValue() == null ? 0.0 : result.scalarValue();
    }
}
