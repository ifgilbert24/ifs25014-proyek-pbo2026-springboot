package org.delcom.proyek;

import com.sun.net.httpserver.HttpServer;
import org.delcom.proyek.adapter.ai.InMemoryBiPlanner;
import org.delcom.proyek.adapter.ai.OpenAiBiPlanner;
import org.delcom.proyek.adapter.ai.QueryPlanJsonCodec;
import org.delcom.proyek.domain.entity.BiConversationTurn;
import org.delcom.proyek.domain.entity.BiPlanContext;
import org.delcom.proyek.domain.entity.BiPlanResponse;
import org.delcom.proyek.domain.entity.ChartType;
import org.delcom.proyek.domain.entity.DatePeriod;
import org.delcom.proyek.domain.entity.GroupBy;
import org.delcom.proyek.domain.entity.QueryFilters;
import org.delcom.proyek.domain.entity.QueryIntent;
import org.delcom.proyek.domain.entity.QueryMetric;
import org.delcom.proyek.domain.entity.QueryPlan;
import org.delcom.proyek.domain.entity.TransactionType;
import org.delcom.proyek.domain.exception.DomainException;
import org.delcom.proyek.domain.exception.ValidationException;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class BiPlannerServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 11, 30);
    private static final ZoneId JAKARTA = ZoneId.of("Asia/Jakarta");

    @Test
    void jsonCodecRoundTripsAndStripsUserId() throws Exception {
        assertThrows(DomainException.class, () -> QueryPlanJsonCodec.parse(null));
        assertThrows(DomainException.class, () -> QueryPlanJsonCodec.parse("  "));
        assertThrows(DomainException.class, () -> QueryPlanJsonCodec.parse("[]"));
        assertThrows(DomainException.class, () -> QueryPlanJsonCodec.parse("{invalid}"));
        assertThrows(DomainException.class, () -> QueryPlanJsonCodec.parse("{\"intent\":\"aggregate\",\"filters\":{\"type\":\"OTHER\"}}"));

        String rawWithInjectedUserId = """
                {
                  "user_id": 999,
                  "intent": "compare_periods",
                  "metric": "sum",
                  "filters": { "type": "PENGELUARAN", "category": "Makanan" },
                  "periods": [
                    { "label": "", "from": "2026-11-01", "to": "2026-11-30" },
                    { "label": "Bulan lalu", "from": "2026-10-01", "to": "2026-10-31" }
                  ],
                  "group_by": "none",
                  "limit": null,
                  "chart": "bar",
                  "clarification_message": null,
                  "suggested_interpretations": ["", "Pilihan 1"]
                }
                """;
        QueryPlan parsed = QueryPlanJsonCodec.parse(rawWithInjectedUserId);
        assertEquals(QueryIntent.COMPARE_PERIODS, parsed.intent());
        assertEquals(TransactionType.EXPENSE, parsed.filters().type());
        assertEquals("Makanan", parsed.filters().category());
        assertEquals("2026-11-01 s.d. 2026-11-30", parsed.periods().getFirst().label());
        assertEquals(List.of("Pilihan 1"), parsed.suggestedInterpretations());

        String canonical = QueryPlanJsonCodec.toJson(parsed);
        assertFalse(canonical.contains("user_id"));

        QueryPlan incomeAndDefaults = QueryPlanJsonCodec.parse("""
                {
                  "intent": "clarify",
                  "filters": { "type": "PEMASUKAN" },
                  "limit": 5,
                  "clarification_message": "Maksud Anda?",
                  "suggested_interpretations": ["A", "B"]
                }
                """);
        assertEquals(QueryMetric.SUM, incomeAndDefaults.metric());
        assertEquals(TransactionType.INCOME, incomeAndDefaults.filters().type());
        assertEquals(5, incomeAndDefaults.limit());
        String incomeJson = QueryPlanJsonCodec.toJson(incomeAndDefaults);
        assertTrue(incomeJson.contains("Maksud Anda?"));

        QueryPlan nullFiltersJson = QueryPlanJsonCodec.parse("""
                {
                  "intent": "aggregate",
                  "metric": "count",
                  "filters": "not-an-object",
                  "periods": "not-an-array",
                  "suggested_interpretations": "not-an-array"
                }
                """);
        assertEquals(QueryFilters.NONE, nullFiltersJson.filters());
        assertTrue(nullFiltersJson.periods().isEmpty());
        assertNotNull(QueryPlanJsonCodec.toJson(nullFiltersJson));

        QueryPlan blankFilterType = QueryPlanJsonCodec.parse("""
                {
                  "intent": "aggregate",
                  "metric": "sum",
                  "filters": { "type": null, "category": "Makanan" },
                  "clarification_message": "   "
                }
                """);
        assertNull(blankFilterType.filters().type());
        assertNull(blankFilterType.clarificationMessage());
        assertNull(QueryPlanJsonCodec.parse("{\"intent\":\"aggregate\",\"metric\":\"sum\",\"filters\":{\"type\":\"   \"}}").filters().type());
    }

    @Test
    void inMemoryBiPlannerCoversAllIntentsPeriodsAndFollowUps() throws Exception {
        InMemoryBiPlanner planner = new InMemoryBiPlanner();
        assertThrows(ValidationException.class, () -> planner.planQuestion(null));
        assertThrows(ValidationException.class, () -> planner.planQuestion(new BiPlanContext(null, TODAY, JAKARTA, List.of(), List.of())));
        assertThrows(ValidationException.class, () -> planner.planQuestion(ctx("   ", List.of())));
        assertNotNull(planner.planQuestion(new BiPlanContext("Total pengeluaran bulan ini", null, JAKARTA, List.of(), List.of())));

        // Out of scope
        BiPlanResponse oos = planner.planQuestion(ctx("Hapus transaksi saya hari ini", List.of()));
        assertEquals(QueryIntent.OUT_OF_SCOPE, oos.plan().intent());
        assertEquals(QueryIntent.OUT_OF_SCOPE,
                planner.planQuestion(ctx("Lihat pengeluaran pengguna lain", List.of())).plan().intent());

        // Ambiguous
        BiPlanResponse ambigExpense = planner.planQuestion(ctx("pengeluaran?", List.of()));
        assertEquals(QueryIntent.CLARIFY, ambigExpense.plan().intent());
        assertEquals(3, ambigExpense.plan().suggestedInterpretations().size());
        BiPlanResponse ambigIncome = planner.planQuestion(ctx("pemasukan", List.of()));
        assertEquals(QueryIntent.CLARIFY, ambigIncome.plan().intent());

        // Scalar metrics & filters
        BiPlanResponse sumMakan = planner.planQuestion(ctx("Berapa total pengeluaran makan bulan ini?", List.of()));
        assertEquals(QueryIntent.AGGREGATE, sumMakan.plan().intent());
        assertEquals(QueryMetric.SUM, sumMakan.plan().metric());
        assertEquals(TransactionType.EXPENSE, sumMakan.plan().filters().type());
        assertEquals("Makanan", sumMakan.plan().filters().category());

        assertEquals(QueryMetric.AVG, planner.planQuestion(ctx("Rata-rata pengeluaran transport 30 hari terakhir", List.of())).plan().metric());
        assertEquals(QueryMetric.COUNT, planner.planQuestion(ctx("Berapa kali transaksi pemasukan gaji 3 bulan terakhir?", List.of())).plan().metric());
        assertEquals(QueryMetric.MIN, planner.planQuestion(ctx("Pengeluaran paling kecil kemarin", List.of())).plan().metric());
        assertEquals(QueryMetric.MAX, planner.planQuestion(ctx("Nilai maksimal pemasukan hari ini", List.of())).plan().metric());

        // Relative periods
        assertEquals("Minggu ini", planner.planQuestion(ctx("Total pengeluaran minggu ini", List.of())).plan().periods().getFirst().label());
        assertEquals("Minggu lalu", planner.planQuestion(ctx("Total pengeluaran minggu lalu", List.of())).plan().periods().getFirst().label());
        assertEquals("Bulan lalu", planner.planQuestion(ctx("Total pengeluaran bulan lalu", List.of())).plan().periods().getFirst().label());
        assertEquals("Tahun ini", planner.planQuestion(ctx("Total pengeluaran tahun ini", List.of())).plan().periods().getFirst().label());
        assertEquals("Tahun lalu", planner.planQuestion(ctx("Total pengeluaran tahun lalu", List.of())).plan().periods().getFirst().label());
        DatePeriod decPeriod = planner.planQuestion(ctx("Total pengeluaran desember", List.of())).plan().periods().getFirst();
        assertEquals(2025, decPeriod.from().getYear());
        QueryPlan customCat = planner.planQuestion(new BiPlanContext(
                "Total pengeluaran Kopi bulan ini", TODAY, JAKARTA, List.of("Kopi"), List.of())).plan();
        assertEquals("Kopi", customCat.filters().category());

        // Grouped & Trend & Top-N & Compare
        assertEquals(GroupBy.CATEGORY, planner.planQuestion(ctx("Pengeluaran per kategori bulan ini", List.of())).plan().groupBy());
        assertEquals(QueryIntent.COMPARE_PERIODS, planner.planQuestion(ctx("Pemasukan vs pengeluaran bulan ini", List.of())).plan().intent());
        assertEquals(GroupBy.TYPE, planner.planQuestion(ctx("Ringkasan transaksi per tipe bulan ini", List.of())).plan().groupBy());

        BiPlanResponse topN = planner.planQuestion(ctx("3 pengeluaran terbesar bulan ini apa saja?", List.of()));
        assertEquals(QueryIntent.TOP_N, topN.plan().intent());
        assertEquals(3, topN.plan().limit());
        assertEquals(5, planner.planQuestion(ctx("Pengeluaran terbesar bulan ini apa saja?", List.of())).plan().limit());
        assertEquals(5, planner.planQuestion(ctx("5 pengeluaran terbesar minggu ini", List.of())).plan().limit());
        assertEquals(QueryIntent.AGGREGATE, planner.planQuestion(ctx("Nilai maksimal pengeluaran terbesar bulan ini", List.of())).plan().intent());
        assertEquals(QueryIntent.AGGREGATE, planner.planQuestion(ctx("Tagihan tertinggi bulan ini", List.of())).plan().intent());

        BiPlanResponse dailyTrend = planner.planQuestion(ctx("Tren pengeluaran harian", List.of()));
        assertEquals(QueryIntent.TREND, dailyTrend.plan().intent());
        assertEquals(GroupBy.DAY, dailyTrend.plan().groupBy());
        assertEquals(ChartType.LINE, dailyTrend.plan().chart());
        QueryPlan monthlyTrend = planner.planQuestion(ctx("Tren pemasukan bulanan tahun ini", List.of())).plan();
        assertEquals(GroupBy.MONTH, monthlyTrend.groupBy());
        assertEquals(QueryIntent.TREND, planner.planQuestion(ctx("Tren pengeluaran november", List.of())).plan().intent());

        BiPlanResponse cmpMonths = planner.planQuestion(ctx("Bandingkan pemasukan Oktober dan November", List.of()));
        assertEquals(QueryIntent.COMPARE_PERIODS, cmpMonths.plan().intent());
        assertEquals(2, cmpMonths.plan().periods().size());
        assertEquals(QueryIntent.COMPARE_PERIODS, planner.planQuestion(ctx("Bandingkan pengeluaran Oktober dan Oktober", List.of())).plan().intent());
        assertEquals(QueryIntent.COMPARE_PERIODS, planner.planQuestion(ctx("Bandingkan pengeluaran minggu ini vs minggu lalu", List.of())).plan().intent());
        assertEquals(QueryIntent.COMPARE_PERIODS, planner.planQuestion(ctx("Bandingkan pengeluaran tahun ini dan tahun lalu", List.of())).plan().intent());
        assertEquals(QueryIntent.COMPARE_PERIODS, planner.planQuestion(ctx("Bandingkan pengeluaran bulan ini dan bulan lalu", List.of())).plan().intent());

        // Follow-up conversation context
        List<BiConversationTurn> history = List.of(
                new BiConversationTurn("Total pengeluaran makan bulan ini?", sumMakan.plan())
        );
        BiPlanResponse followCompare = planner.planQuestion(ctx("bandingkan dengan bulan lalu", history));
        assertEquals(QueryIntent.COMPARE_PERIODS, followCompare.plan().intent());
        assertEquals("Makanan", followCompare.plan().filters().category());

        BiPlanResponse followCompareWeek = planner.planQuestion(ctx("bandingkan dengan minggu lalu", history));
        assertEquals("Minggu lalu", followCompareWeek.plan().periods().get(1).label());

        BiPlanResponse followSwitch = planner.planQuestion(ctx("kalau pemasukan?", history));
        assertEquals(TransactionType.INCOME, followSwitch.plan().filters().type());

        BiPlanResponse followSwitchCat = planner.planQuestion(ctx("bagaimana dengan transport?", history));
        assertEquals("Transport", followSwitchCat.plan().filters().category());

        BiPlanResponse followUnmatched = planner.planQuestion(ctx("Total pemasukan tahun ini", history));
        assertEquals(QueryIntent.AGGREGATE, followUnmatched.plan().intent());

        QueryPlan emptyPeriodPrev = new QueryPlan(QueryIntent.AGGREGATE, QueryMetric.SUM, QueryFilters.NONE, List.of(), GroupBy.NONE, null, ChartType.NUMBER, null, List.of());
        List<BiConversationTurn> emptyPeriodHistory = List.of(new BiConversationTurn("q", emptyPeriodPrev));
        assertNotNull(planner.planQuestion(ctx("bandingkan dengan bulan lalu", emptyPeriodHistory)));
        assertNotNull(planner.planQuestion(ctx("kalau pengeluaran bulan ini?", emptyPeriodHistory)));

        // Ignored clarify and out-of-scope history turns
        BiPlanResponse afterClarify = planner.planQuestion(ctx("kalau pengeluaran bulan ini?",
                List.of(new BiConversationTurn("pengeluaran", ambigExpense.plan()))));
        assertEquals(QueryIntent.AGGREGATE, afterClarify.plan().intent());
        assertNull(afterClarify.plan().clarificationMessage());
        BiPlanResponse afterOos = planner.planQuestion(ctx("kalau pengeluaran bulan ini?",
                List.of(new BiConversationTurn("hapus", oos.plan()))));
        assertEquals(QueryIntent.AGGREGATE, afterOos.plan().intent());
        assertEquals(QueryIntent.AGGREGATE, planner.planQuestion(ctx("Total pemasukan dan pengeluaran bulan ini", List.of())).plan().intent());
    }

    @Test
    void openAiBiPlannerParsesMockServerAndHandlesErrors() throws Exception {
        AtomicInteger status = new AtomicInteger(200);
        AtomicReference<String> responseBody = new AtomicReference<>();

        HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/v1/chat/completions", exchange -> {
            byte[] bytes = responseBody.get().getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status.get(), bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });
        server.start();

        try {
            String baseUrl = "http://localhost:" + server.getAddress().getPort() + "/v1";
            OpenAiBiPlanner planner = new OpenAiBiPlanner(baseUrl, "secret", "gpt-4o-mini");

            responseBody.set("""
                    {"choices":[{"message":{"content":"```json\\n{\\"intent\\":\\"aggregate\\",\\"metric\\":\\"sum\\",\\"filters\\":{\\"type\\":\\"EXPENSE\\",\\"category\\":\\"Makanan\\"},\\"periods\\":[{\\"label\\":\\"Bulan ini\\",\\"from\\":\\"2026-11-01\\",\\"to\\":\\"2026-11-30\\"}],\\"group_by\\":\\"none\\",\\"limit\\":null,\\"chart\\":\\"number\\"}\\n```"}}]}
                    """);

            QueryPlan prevPlan = new QueryPlan(
                    QueryIntent.AGGREGATE, QueryMetric.SUM, QueryFilters.NONE,
                    List.of(new DatePeriod("Bulan ini", LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30))),
                    GroupBy.NONE, null, ChartType.NUMBER, null, List.of()
            );
            BiPlanResponse res = planner.planQuestion(new BiPlanContext(
                    "Total makan bulan ini?",
                    TODAY,
                    JAKARTA,
                    List.of(),
                    List.of(new BiConversationTurn("Total bulan ini?", prevPlan))
            ));
            assertEquals("gpt-4o-mini", res.modelName());
            assertEquals(QueryIntent.AGGREGATE, res.plan().intent());

            responseBody.set("""
                    {"choices":[{"message":{"content":"tidak ada kurung kurawal"}}]}
                    """);
            assertThrows(DomainException.class, () -> planner.planQuestion(ctx("q", List.of())));

            responseBody.set("""
                    {"choices":[{"message":{"content":"} terbalik {"}}]}
                    """);
            assertThrows(DomainException.class, () -> planner.planQuestion(ctx("q", List.of())));

            responseBody.set("not-json");
            assertThrows(DomainException.class, () -> planner.planQuestion(ctx("q", List.of())));

            status.set(500);
            responseBody.set("err");
            assertThrows(DomainException.class, () -> planner.planQuestion(ctx("q", List.of())));
        } finally {
            server.stop(0);
        }

        OpenAiBiPlanner missing = new OpenAiBiPlanner(null, null, null);
        assertThrows(ValidationException.class, () -> missing.planQuestion(null));
        assertThrows(ValidationException.class, () -> missing.planQuestion(new BiPlanContext(null, TODAY, JAKARTA, List.of(), List.of())));
        assertThrows(ValidationException.class, () -> missing.planQuestion(ctx(" ", List.of())));
        assertThrows(DomainException.class, () -> missing.planQuestion(ctx("q", List.of())));
        assertThrows(DomainException.class, () -> new OpenAiBiPlanner("http://localhost", "", "m").planQuestion(ctx("q", List.of())));
        assertThrows(DomainException.class, () -> new OpenAiBiPlanner("http://localhost", "k", "").planQuestion(ctx("q", List.of())));

        HttpClient ioClient = mock(HttpClient.class);
        when(ioClient.send(any(HttpRequest.class), any())).thenThrow(new IOException("down"));
        assertThrows(DomainException.class, () -> new OpenAiBiPlanner("http://localhost", "k", "m", ioClient).planQuestion(ctx("q", List.of())));

        HttpClient intClient = mock(HttpClient.class);
        when(intClient.send(any(HttpRequest.class), any())).thenThrow(new InterruptedException("stop"));
        assertThrows(DomainException.class, () -> new OpenAiBiPlanner("http://localhost", "k", "m", intClient).planQuestion(ctx("q", List.of())));
        assertTrue(Thread.interrupted());

        @SuppressWarnings("unchecked")
        HttpResponse<Object> lowResp = mock(HttpResponse.class);
        when(lowResp.statusCode()).thenReturn(199);
        HttpClient lowClient = mock(HttpClient.class);
        when(lowClient.send(any(HttpRequest.class), any())).thenReturn(lowResp);
        assertThrows(DomainException.class, () -> new OpenAiBiPlanner("http://localhost", "k", "m", lowClient).planQuestion(ctx("q", List.of())));
    }

    private static BiPlanContext ctx(String question, List<BiConversationTurn> history) {
        return new BiPlanContext(question, TODAY, JAKARTA, List.of("Makanan", "Transport"), history);
    }
}
