package org.delcom.proyek;

import org.delcom.proyek.domain.entity.AggregateMetricResult;
import org.delcom.proyek.domain.entity.BiConversationTurn;
import org.delcom.proyek.domain.entity.BiPlanContext;
import org.delcom.proyek.domain.entity.BiPlanResponse;
import org.delcom.proyek.domain.entity.ChartType;
import org.delcom.proyek.domain.entity.DatePeriod;
import org.delcom.proyek.domain.entity.GroupBy;
import org.delcom.proyek.domain.entity.GroupedDataPoint;
import org.delcom.proyek.domain.entity.NlBiAdminStats;
import org.delcom.proyek.domain.entity.NlQuestionRecord;
import org.delcom.proyek.domain.entity.PeriodComparison;
import org.delcom.proyek.domain.entity.QueryFilters;
import org.delcom.proyek.domain.entity.QueryIntent;
import org.delcom.proyek.domain.entity.QueryMetric;
import org.delcom.proyek.domain.entity.QueryPlan;
import org.delcom.proyek.domain.entity.QueryResult;
import org.delcom.proyek.domain.entity.QuestionStatus;
import org.delcom.proyek.domain.entity.TransactionType;
import org.delcom.proyek.domain.exception.ValidationException;
import org.delcom.proyek.usecase.BiRateLimiter;
import org.delcom.proyek.usecase.QueryPlanValidator;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NlBiDomainAndValidatorTest {

    @Test
    void coversEnumsAndDomainRecords() {
        for (QueryIntent intent : QueryIntent.values()) {
            assertEquals(intent, QueryIntent.fromWire(intent.wireValue().toUpperCase()));
        }
        assertThrows(IllegalArgumentException.class, () -> QueryIntent.fromWire(null));
        assertThrows(IllegalArgumentException.class, () -> QueryIntent.fromWire("   "));
        assertThrows(IllegalArgumentException.class, () -> QueryIntent.fromWire("delete_all"));

        for (QueryMetric metric : QueryMetric.values()) {
            assertEquals(metric, QueryMetric.fromWire(metric.wireValue().toUpperCase()));
            assertNotNull(metric.label());
        }
        assertThrows(IllegalArgumentException.class, () -> QueryMetric.fromWire(null));
        assertThrows(IllegalArgumentException.class, () -> QueryMetric.fromWire(" "));
        assertThrows(IllegalArgumentException.class, () -> QueryMetric.fromWire("median"));

        for (GroupBy gb : GroupBy.values()) {
            assertEquals(gb, GroupBy.fromWire(gb.wireValue()));
            assertNotNull(gb.label());
        }
        assertEquals(GroupBy.NONE, GroupBy.fromWire(null));
        assertEquals(GroupBy.NONE, GroupBy.fromWire("  "));
        assertThrows(IllegalArgumentException.class, () -> GroupBy.fromWire("unknown"));

        for (ChartType chart : ChartType.values()) {
            assertEquals(chart, ChartType.fromWire(chart.wireValue()));
        }
        assertEquals(ChartType.NUMBER, ChartType.fromWire(null));
        assertEquals(ChartType.NUMBER, ChartType.fromWire("  "));
        assertThrows(IllegalArgumentException.class, () -> ChartType.fromWire("pie"));

        QueryFilters emptyCat = new QueryFilters(TransactionType.EXPENSE, "   ");
        assertNull(emptyCat.category());
        QueryFilters validFilters = new QueryFilters(TransactionType.INCOME, " Gaji ");
        assertEquals("Gaji", validFilters.category());

        DatePeriod p1 = new DatePeriod("Nov", LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30));
        QueryPlan defaultsPlan = new QueryPlan(QueryIntent.AGGREGATE, QueryMetric.SUM, null, null, null, null, null, null, null);
        assertEquals(QueryFilters.NONE, defaultsPlan.filters());
        assertTrue(defaultsPlan.periods().isEmpty());
        assertEquals(GroupBy.NONE, defaultsPlan.groupBy());
        assertEquals(ChartType.NUMBER, defaultsPlan.chart());
        assertTrue(defaultsPlan.suggestedInterpretations().isEmpty());

        BiPlanContext ctxNullLists = new BiPlanContext("Q", LocalDate.now(), ZoneId.of("Asia/Jakarta"), null, null);
        assertTrue(ctxNullLists.availableCategories().isEmpty());
        assertTrue(ctxNullLists.conversationHistory().isEmpty());

        BiConversationTurn turn = new BiConversationTurn("Q", defaultsPlan);
        BiPlanContext ctx = new BiPlanContext("Q2", LocalDate.now(), ZoneId.of("Asia/Jakarta"), List.of("Makanan"), List.of(turn));
        assertEquals(1, ctx.availableCategories().size());
        assertEquals(1, ctx.conversationHistory().size());

        BiPlanResponse resp = new BiPlanResponse(defaultsPlan, "{}", "model");
        assertEquals("model", resp.modelName());

        AggregateMetricResult agg = new AggregateMetricResult(100.0, 2);
        assertEquals(2, agg.transactionCount());
        GroupedDataPoint pt = new GroupedDataPoint("Makanan", 50.0, 1);
        assertEquals("Makanan", pt.label());
        PeriodComparison cmp = new PeriodComparison(p1, 100.0, 1, p1, 50.0, 1, 50.0, 100.0);
        assertEquals(50.0, cmp.difference());

        QueryResult nullListsResult = new QueryResult(
                1, "Q", defaultsPlan, "{}", "m", QuestionStatus.SUCCESS, 10L,
                100.0, 1L, null, null, null, "sum", "exp"
        );
        assertTrue(nullListsResult.groupedPoints().isEmpty());
        assertTrue(nullListsResult.topTransactions().isEmpty());

        NlQuestionRecord rec = new NlQuestionRecord(1, 1, "Q", "{}", QuestionStatus.SUCCESS, 5L, "m", 1, "ok", LocalDateTime.now());
        assertEquals(1, rec.rating());

        NlBiAdminStats nullMapStats = new NlBiAdminStats(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, null);
        assertTrue(nullMapStats.countByModel().isEmpty());
        NlBiAdminStats withMapStats = new NlBiAdminStats(1, 1, 0, 0, 0, 0, 0, 5, 5, 1, 1, 100, Map.of("m", 1L));
        assertEquals(1L, withMapStats.countByModel().get("m"));
    }

    @Test
    void validatesQueryPlansAndEnforcesRateLimits() throws Exception {
        QueryPlanValidator validator = new QueryPlanValidator();
        DatePeriod validPeriod = new DatePeriod("Nov", LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30));

        assertThrows(ValidationException.class, () -> validator.validate(null));
        assertThrows(ValidationException.class, () -> validator.validate(
                new QueryPlan(null, QueryMetric.SUM, null, List.of(validPeriod), null, null, null, null, null)));
        assertThrows(ValidationException.class, () -> validator.validate(
                new QueryPlan(QueryIntent.AGGREGATE, null, null, List.of(validPeriod), null, null, null, null, null)));

        // CLARIFY & OUT_OF_SCOPE
        assertThrows(ValidationException.class, () -> validator.validate(
                new QueryPlan(QueryIntent.CLARIFY, QueryMetric.SUM, null, List.of(), null, null, null, null, null)));
        assertThrows(ValidationException.class, () -> validator.validate(
                new QueryPlan(QueryIntent.OUT_OF_SCOPE, QueryMetric.SUM, null, List.of(), null, null, null, "   ", null)));
        validator.validate(new QueryPlan(QueryIntent.CLARIFY, QueryMetric.SUM, null, List.of(), null, null, null, "Pilih:", List.of()));
        validator.validate(new QueryPlan(QueryIntent.OUT_OF_SCOPE, QueryMetric.SUM, null, List.of(), null, null, null, "Tidak didukung.", List.of()));

        // AGGREGATE
        assertThrows(ValidationException.class, () -> validator.validate(
                new QueryPlan(QueryIntent.AGGREGATE, QueryMetric.SUM, null, List.of(), null, null, null, null, null)));
        assertThrows(ValidationException.class, () -> validator.validate(
                new QueryPlan(QueryIntent.AGGREGATE, QueryMetric.SUM, null,
                        List.of(new DatePeriod("bad", null, LocalDate.of(2026, 11, 1))), null, null, null, null, null)));
        assertThrows(ValidationException.class, () -> validator.validate(
                new QueryPlan(QueryIntent.AGGREGATE, QueryMetric.SUM, null,
                        List.of(new DatePeriod("bad", LocalDate.of(2026, 11, 1), null)), null, null, null, null, null)));
        assertThrows(ValidationException.class, () -> validator.validate(
                new QueryPlan(QueryIntent.AGGREGATE, QueryMetric.SUM, null,
                        List.of(new DatePeriod("bad", LocalDate.of(2026, 11, 10), LocalDate.of(2026, 11, 1))), null, null, null, null, null)));
        assertThrows(ValidationException.class, () -> validator.validate(
                new QueryPlan(QueryIntent.AGGREGATE, QueryMetric.SUM, null,
                        List.of(new DatePeriod("too-long", LocalDate.of(2015, 1, 1), LocalDate.of(2026, 1, 1))), null, null, null, null, null)));
        validator.validate(new QueryPlan(QueryIntent.AGGREGATE, QueryMetric.SUM, null, List.of(validPeriod), GroupBy.CATEGORY, null, ChartType.BAR, null, null));

        // COMPARE_PERIODS
        assertThrows(ValidationException.class, () -> validator.validate(
                new QueryPlan(QueryIntent.COMPARE_PERIODS, QueryMetric.SUM, null, List.of(validPeriod), null, null, null, null, null)));
        validator.validate(new QueryPlan(QueryIntent.COMPARE_PERIODS, QueryMetric.SUM, null, List.of(validPeriod, validPeriod), null, null, ChartType.BAR, null, null));

        // TOP_N
        assertThrows(ValidationException.class, () -> validator.validate(
                new QueryPlan(QueryIntent.TOP_N, QueryMetric.MAX, null, List.of(), null, 5, ChartType.TABLE, null, null)));
        assertThrows(ValidationException.class, () -> validator.validate(
                new QueryPlan(QueryIntent.TOP_N, QueryMetric.MAX, null, List.of(validPeriod), null, null, ChartType.TABLE, null, null)));
        assertThrows(ValidationException.class, () -> validator.validate(
                new QueryPlan(QueryIntent.TOP_N, QueryMetric.MAX, null, List.of(validPeriod), null, 0, ChartType.TABLE, null, null)));
        assertThrows(ValidationException.class, () -> validator.validate(
                new QueryPlan(QueryIntent.TOP_N, QueryMetric.MAX, null, List.of(validPeriod), null, 51, ChartType.TABLE, null, null)));
        validator.validate(new QueryPlan(QueryIntent.TOP_N, QueryMetric.MAX, null, List.of(validPeriod), null, 5, ChartType.TABLE, null, null));

        // TREND
        assertThrows(ValidationException.class, () -> validator.validate(
                new QueryPlan(QueryIntent.TREND, QueryMetric.SUM, null, List.of(), GroupBy.DAY, null, ChartType.LINE, null, null)));
        assertThrows(ValidationException.class, () -> validator.validate(
                new QueryPlan(QueryIntent.TREND, QueryMetric.SUM, null, List.of(validPeriod), GroupBy.CATEGORY, null, ChartType.LINE, null, null)));
        validator.validate(new QueryPlan(QueryIntent.TREND, QueryMetric.SUM, null, List.of(validPeriod), GroupBy.DAY, null, ChartType.LINE, null, null));
        validator.validate(new QueryPlan(QueryIntent.TREND, QueryMetric.SUM, null, List.of(validPeriod), GroupBy.MONTH, null, ChartType.LINE, null, null));

        // RateLimiter
        assertThrows(IllegalArgumentException.class, () -> new BiRateLimiter(0));
        MutableClock clock = new MutableClock(Instant.parse("2026-11-30T10:00:00Z"));
        BiRateLimiter limiter = new BiRateLimiter(2, clock);
        limiter.checkAndConsume(1);
        limiter.checkAndConsume(1);
        assertThrows(ValidationException.class, () -> limiter.checkAndConsume(1));
        clock.advanceSeconds(61);
        limiter.checkAndConsume(1);
        assertNotNull(new BiRateLimiter(5));
    }

    private static final class MutableClock extends Clock {
        private Instant current;

        private MutableClock(Instant start) {
            this.current = start;
        }

        void advanceSeconds(long seconds) {
            current = current.plusSeconds(seconds);
        }

        @Override
        public ZoneId getZone() {
            return ZoneId.of("UTC");
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return current;
        }
    }
}
