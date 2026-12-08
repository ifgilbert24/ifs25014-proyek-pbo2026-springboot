package org.delcom.proyek;

import org.delcom.proyek.adapter.presenter.BiAnswerPresenter;
import org.delcom.proyek.adapter.presenter.FinancePresenter;
import org.delcom.proyek.domain.entity.ChartType;
import org.delcom.proyek.domain.entity.DatePeriod;
import org.delcom.proyek.domain.entity.GroupBy;
import org.delcom.proyek.domain.entity.GroupedDataPoint;
import org.delcom.proyek.domain.entity.PeriodComparison;
import org.delcom.proyek.domain.entity.QueryFilters;
import org.delcom.proyek.domain.entity.QueryIntent;
import org.delcom.proyek.domain.entity.QueryMetric;
import org.delcom.proyek.domain.entity.QueryPlan;
import org.delcom.proyek.domain.entity.QueryResult;
import org.delcom.proyek.domain.entity.QuestionStatus;
import org.delcom.proyek.domain.entity.Transaction;
import org.delcom.proyek.domain.entity.TransactionType;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BiAnswerPresenterTest {

    @Test
    void formatsSummariesExplanationsChartsAndCsv() {
        BiAnswerPresenter presenter = new BiAnswerPresenter(new FinancePresenter());
        DatePeriod nov = new DatePeriod("Bulan ini", LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30));
        DatePeriod oct = new DatePeriod("Bulan lalu", LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 31));

        assertEquals("5 transaksi", presenter.formatMetricValue(QueryMetric.COUNT, 5.0));
        assertEquals("Rp 150,000.00", presenter.formatMetricValue(QueryMetric.SUM, 150_000.0));

        QueryPlan clarifyPlan = new QueryPlan(QueryIntent.CLARIFY, QueryMetric.SUM, null, List.of(), GroupBy.NONE, null, ChartType.NUMBER, "Pilih:", List.of("A"));
        assertEquals("Pilih:", presenter.formatSummary(clarifyPlan, QuestionStatus.CLARIFY, null, 0, null, List.of(), List.of()));
        QueryPlan oosPlan = new QueryPlan(QueryIntent.OUT_OF_SCOPE, QueryMetric.SUM, null, List.of(), GroupBy.NONE, null, ChartType.NUMBER, "Ditolak", List.of());
        assertEquals("Ditolak", presenter.formatSummary(oosPlan, QuestionStatus.OUT_OF_SCOPE, null, 0, null, List.of(), List.of()));
        assertEquals("Ditolak", presenter.formatSummary(oosPlan, QuestionStatus.SUCCESS, null, 0, null, List.of(), List.of()));
        assertEquals("Pilih:", presenter.formatSummary(clarifyPlan, QuestionStatus.SUCCESS, null, 0, null, List.of(), List.of()));

        QueryPlan scalarPlan = new QueryPlan(QueryIntent.AGGREGATE, QueryMetric.SUM, new QueryFilters(TransactionType.EXPENSE, "Makanan"), List.of(nov), GroupBy.NONE, null, ChartType.NUMBER, null, List.of());
        String emptyMsg = presenter.formatSummary(scalarPlan, QuestionStatus.EMPTY, 0.0, 0, null, List.of(), List.of());
        assertTrue(emptyMsg.contains("2026-11-01"));
        String scalarMsg = presenter.formatSummary(scalarPlan, QuestionStatus.SUCCESS, 120_000.0, 3, null, List.of(), List.of());
        assertTrue(scalarMsg.contains("Rp 120,000.00"));

        QueryPlan allFilterPlan = new QueryPlan(QueryIntent.AGGREGATE, QueryMetric.COUNT, QueryFilters.NONE, List.of(nov), GroupBy.NONE, null, ChartType.NUMBER, null, List.of());
        assertTrue(presenter.formatSummary(allFilterPlan, QuestionStatus.SUCCESS, 4.0, 4, null, List.of(), List.of()).contains("4 transaksi"));

        QueryPlan groupedPlan = new QueryPlan(QueryIntent.AGGREGATE, QueryMetric.SUM, QueryFilters.NONE, List.of(nov), GroupBy.CATEGORY, null, ChartType.BAR, null, List.of());
        List<GroupedDataPoint> points = List.of(
                new GroupedDataPoint("Makanan & Minuman <Kopi>", 100_000.0, 2),
                new GroupedDataPoint("Transportasi Harian Panjang Sekali", 0.0, 1)
        );
        assertTrue(presenter.formatSummary(groupedPlan, QuestionStatus.SUCCESS, null, 3, null, points, List.of()).contains("kategori"));

        QueryPlan trendPlan = new QueryPlan(QueryIntent.TREND, QueryMetric.SUM, QueryFilters.NONE, List.of(nov), GroupBy.DAY, null, ChartType.LINE, null, List.of());
        assertTrue(presenter.formatSummary(trendPlan, QuestionStatus.SUCCESS, null, 3, null, points, List.of()).contains("tren"));

        QueryPlan topPlan = new QueryPlan(QueryIntent.TOP_N, QueryMetric.MAX, QueryFilters.NONE, List.of(nov), GroupBy.NONE, 5, ChartType.TABLE, null, List.of());
        Transaction tx = new Transaction(1, 1, "Beli \"Laptop\", Baru\nDiskon", 10_000_000L, TransactionType.EXPENSE, "Belanja", null, LocalDateTime.of(2026, 11, 5, 10, 0));
        assertTrue(presenter.formatSummary(topPlan, QuestionStatus.SUCCESS, null, 1, null, List.of(), List.of(tx)).contains("1 transaksi terbesar"));

        QueryPlan cmpPlan = new QueryPlan(QueryIntent.COMPARE_PERIODS, QueryMetric.SUM, QueryFilters.NONE, List.of(nov, oct), GroupBy.NONE, null, ChartType.BAR, null, List.of());
        PeriodComparison cmpPos = new PeriodComparison(nov, 200_000.0, 2, oct, 100_000.0, 1, 100_000.0, 100.0);
        PeriodComparison cmpNeg = new PeriodComparison(nov, 50_000.0, 1, oct, 100_000.0, 1, -50_000.0, -50.0);
        PeriodComparison cmpZero = new PeriodComparison(nov, 0.0, 0, oct, 0.0, 0, 0.0, null);
        assertTrue(presenter.formatSummary(cmpPlan, QuestionStatus.SUCCESS, null, 3, cmpPos, List.of(), List.of()).contains("+Rp 100,000.00"));
        assertTrue(presenter.formatSummary(cmpPlan, QuestionStatus.SUCCESS, null, 2, cmpNeg, List.of(), List.of()).contains("-Rp 50,000.00"));
        assertTrue(presenter.formatSummary(cmpPlan, QuestionStatus.SUCCESS, null, 0, cmpZero, List.of(), List.of()).contains("bernilai 0"));

        // Explanations
        String expScalar = presenter.formatExplanation(scalarPlan, "in-memory-bi-planner");
        assertTrue(expScalar.contains("bantuan AI"));
        String expCmp = presenter.formatExplanation(cmpPlan, "gpt");
        assertTrue(expCmp.contains(" vs "));
        String expTop = presenter.formatExplanation(topPlan, "gpt");
        assertTrue(expTop.contains("5 teratas"));
        String expClarify = presenter.formatExplanation(clarifyPlan, "gpt");
        assertTrue(expClarify.contains("clarify"));

        // SVG charts
        assertEquals("", presenter.renderBarChartSvg(null, QueryMetric.SUM));
        assertEquals("", presenter.renderBarChartSvg(List.of(), QueryMetric.SUM));
        String barSvg = presenter.renderBarChartSvg(points, QueryMetric.SUM);
        assertTrue(barSvg.contains("<svg") && barSvg.contains("&amp;"));
        assertTrue(presenter.renderBarChartSvg(List.of(new GroupedDataPoint("Zero", 0.0, 1)), QueryMetric.SUM).contains("<rect"));

        assertEquals("", presenter.renderLineChartSvg(null, QueryMetric.SUM));
        assertEquals("", presenter.renderLineChartSvg(List.of(), QueryMetric.SUM));
        assertTrue(presenter.renderLineChartSvg(List.of(new GroupedDataPoint("2026-11-01", 0.0, 1)), QueryMetric.SUM).contains("<circle"));
        List<GroupedDataPoint> manyPoints = java.util.stream.IntStream.rangeClosed(1, 10)
                .mapToObj(i -> new GroupedDataPoint("2026-11-" + String.format("%02d", i), i * 1000.0, 1))
                .toList();
        assertTrue(presenter.renderLineChartSvg(manyPoints, QueryMetric.SUM).contains("<polyline"));

        // CSV exports
        assertTrue(presenter.toCsv(new QueryResult(1, "q", topPlan, "{}", "m", QuestionStatus.SUCCESS, 1, null, 1, null, List.of(), List.of(tx), "s", "e")).contains("\"Beli \"\"Laptop\"\", Baru\nDiskon\""));
        Transaction txQuote = new Transaction(2, 1, "Beli \"Mouse\"", 50_000L, TransactionType.EXPENSE, "Belanja", null, LocalDateTime.of(2026, 11, 5, 10, 0));
        Transaction txNewline = new Transaction(3, 1, "Baris1\nBaris2", 50_000L, TransactionType.EXPENSE, "Belanja", null, LocalDateTime.of(2026, 11, 5, 10, 0));
        assertTrue(presenter.toCsv(new QueryResult(1, "q", topPlan, "{}", "m", QuestionStatus.SUCCESS, 1, null, 2, null, List.of(), List.of(txQuote, txNewline), "s", "e")).contains("\"Baris1\nBaris2\""));
        assertTrue(presenter.toCsv(new QueryResult(1, "q", groupedPlan, "{}", "m", QuestionStatus.SUCCESS, 1, null, 2, null, points, List.of(), "s", "e")).contains("Kelompok,Nilai,Jumlah Transaksi"));
        assertTrue(presenter.toCsv(new QueryResult(1, "q", cmpPlan, "{}", "m", QuestionStatus.SUCCESS, 1, null, 3, cmpPos, List.of(), List.of(), "s", "e")).contains("Periode,Rentang,Nilai,Jumlah Transaksi"));
        assertTrue(presenter.toCsv(new QueryResult(1, "q", scalarPlan, "{}", "m", QuestionStatus.SUCCESS, 1, 50_000.0, 1, null, List.of(), List.of(), "s", "e")).contains("50000"));
        assertTrue(presenter.toCsv(new QueryResult(1, "q", scalarPlan, "{}", "m", QuestionStatus.EMPTY, 1, null, 0, null, List.of(), List.of(), "s", "e")).contains(",0,0"));
    }
}
