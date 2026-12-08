package org.delcom.proyek.adapter.presenter;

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

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Formats NL-BI query results into natural-language summaries, audit explanations,
 * accessible inline SVG bar/line charts, and RFC-4180 CSV exports.
 */
public class BiAnswerPresenter {

    private final FinancePresenter financePresenter;

    public BiAnswerPresenter(FinancePresenter financePresenter) {
        this.financePresenter = Objects.requireNonNull(financePresenter, "financePresenter tidak boleh null");
    }

    /**
     * Formats a metric value as count or Rupiah currency.
     */
    public String formatMetricValue(QueryMetric metric, double value) {
        if (metric == QueryMetric.COUNT) {
            return String.format(Locale.US, "%,d transaksi", Math.round(value));
        }
        return financePresenter.formatCurrency(Math.round(value));
    }

    /**
     * Produces a concise Indonesian summary sentence matching the query outcome.
     */
    public String formatSummary(
            QueryPlan plan,
            QuestionStatus status,
            Double scalarValue,
            long transactionCount,
            PeriodComparison comparison,
            List<GroupedDataPoint> groupedPoints,
            List<Transaction> topTransactions
    ) {
        if (status == QuestionStatus.CLARIFY || status == QuestionStatus.OUT_OF_SCOPE) {
            return plan.clarificationMessage();
        }
        String rangeText = formatPeriodRange(plan);
        if (status == QuestionStatus.EMPTY) {
            return "Tidak ada transaksi yang cocok pada rentang " + rangeText + ".";
        }
        return switch (plan.intent()) {
            case COMPARE_PERIODS -> formatComparisonSummary(plan.metric(), comparison);
            case TOP_N -> "Menampilkan " + topTransactions.size()
                    + " transaksi terbesar pada periode " + rangeText + ".";
            case TREND -> "Menampilkan tren " + plan.metric().label().toLowerCase(Locale.ROOT)
                    + " (" + groupedPoints.size() + " titik data) pada periode " + rangeText + ".";
            case AGGREGATE -> {
                if (plan.groupBy() != GroupBy.NONE) {
                    yield "Menampilkan rincian " + plan.metric().label().toLowerCase(Locale.ROOT)
                            + " per " + plan.groupBy().label().toLowerCase(Locale.ROOT)
                            + " (" + groupedPoints.size() + " kelompok) pada periode " + rangeText + ".";
                }
                yield plan.metric().label() + " " + describeFilters(plan.filters())
                        + " pada periode " + rangeText + " adalah "
                        + formatMetricValue(plan.metric(), scalarValue)
                        + " (dari " + transactionCount + " transaksi).";
            }
            case CLARIFY, OUT_OF_SCOPE -> plan.clarificationMessage();
        };
    }

    /**
     * Produces a human-readable explanation of how the answer was computed, including AI disclosure.
     */
    public String formatExplanation(QueryPlan plan, String modelName) {
        List<String> lines = new ArrayList<>();
        lines.add("Intent: " + plan.intent().wireValue());
        lines.add("Metrik: " + plan.metric().label());
        lines.add("Filter tipe: " + (plan.filters().type() == null ? "Semua tipe" : plan.filters().type().label()));
        lines.add("Filter kategori: " + (plan.filters().category() == null ? "Semua kategori" : plan.filters().category()));
        if (!plan.periods().isEmpty()) {
            StringBuilder periodLine = new StringBuilder("Periode efektif: ");
            for (int i = 0; i < plan.periods().size(); i++) {
                DatePeriod p = plan.periods().get(i);
                if (i > 0) {
                    periodLine.append(" vs ");
                }
                periodLine.append(p.label()).append(" (").append(p.from()).append(" s.d. ").append(p.to()).append(")");
            }
            lines.add(periodLine.toString());
        }
        lines.add("Pengelompokan: " + plan.groupBy().label());
        if (plan.limit() != null) {
            lines.add("Batas peringkat: " + plan.limit() + " teratas");
        }
        lines.add("Model perencana: " + modelName);
        lines.add("Catatan transparansi: Rencana kueri dibuat dengan bantuan AI; seluruh angka dihitung langsung dari transaksi milik Anda.");
        return String.join("\n", lines);
    }

    /**
     * Renders an accessible inline SVG horizontal bar chart.
     */
    public String renderBarChartSvg(List<GroupedDataPoint> points, QueryMetric metric) {
        if (points == null || points.isEmpty()) {
            return "";
        }
        int width = 640;
        int rowHeight = 36;
        int paddingTop = 20;
        int labelWidth = 170;
        int chartWidth = 310;
        int height = paddingTop + points.size() * rowHeight + 16;

        double maxVal = points.stream().mapToDouble(GroupedDataPoint::value).max().orElse(1.0);
        double safeMax = maxVal <= 0.0 ? 1.0 : maxVal;

        StringBuilder svg = new StringBuilder();
        svg.append("<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 ")
                .append(width).append(' ').append(height)
                .append("\" role=\"img\" aria-label=\"Grafik batang hasil analisis keuangan\" class=\"nlbi-svg-chart\">");

        for (int i = 0; i < points.size(); i++) {
            GroupedDataPoint point = points.get(i);
            int y = paddingTop + i * rowHeight;
            double ratio = Math.max(0.0, point.value()) / safeMax;
            int barW = Math.max(4, (int) Math.round(ratio * chartWidth));
            String valueText = formatMetricValue(metric, point.value());

            svg.append("<text x=\"8\" y=\"").append(y + 18)
                    .append("\" font-size=\"12\" fill=\"#14191F\" font-weight=\"600\">")
                    .append(escapeXml(truncate(point.label(), 22)))
                    .append("</text>");
            svg.append("<rect x=\"").append(labelWidth).append("\" y=\"").append(y + 4)
                    .append("\" width=\"").append(chartWidth).append("\" height=\"20\" rx=\"4\" fill=\"#F3F1EC\"/>");
            svg.append("<rect x=\"").append(labelWidth).append("\" y=\"").append(y + 4)
                    .append("\" width=\"").append(barW).append("\" height=\"20\" rx=\"4\" fill=\"#0F766E\"/>");
            svg.append("<text x=\"").append(labelWidth + chartWidth + 10).append("\" y=\"").append(y + 18)
                    .append("\" font-size=\"11\" font-weight=\"600\" fill=\"#14191F\">")
                    .append(escapeXml(valueText))
                    .append("</text>");
        }
        svg.append("</svg>");
        return svg.toString();
    }

    /**
     * Renders an accessible inline SVG line chart for temporal trends.
     */
    public String renderLineChartSvg(List<GroupedDataPoint> points, QueryMetric metric) {
        if (points == null || points.isEmpty()) {
            return "";
        }
        int width = 640;
        int height = 240;
        int padLeft = 56;
        int padRight = 32;
        int padTop = 24;
        int padBottom = 42;
        int plotW = width - padLeft - padRight;
        int plotH = height - padTop - padBottom;

        double maxVal = points.stream().mapToDouble(GroupedDataPoint::value).max().orElse(1.0);
        double safeMax = maxVal <= 0.0 ? 1.0 : maxVal;

        StringBuilder svg = new StringBuilder();
        svg.append("<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 ")
                .append(width).append(' ').append(height)
                .append("\" role=\"img\" aria-label=\"Grafik garis tren keuangan\" class=\"nlbi-svg-chart\">");
        int baselineY = padTop + plotH;
        int midY = padTop + plotH / 2;
        svg.append("<line x1=\"").append(padLeft).append("\" y1=\"").append(padTop)
                .append("\" x2=\"").append(padLeft + plotW).append("\" y2=\"").append(padTop)
                .append("\" stroke=\"#E7E5E0\" stroke-width=\"1\" stroke-dasharray=\"3 3\"/>");
        svg.append("<line x1=\"").append(padLeft).append("\" y1=\"").append(midY)
                .append("\" x2=\"").append(padLeft + plotW).append("\" y2=\"").append(midY)
                .append("\" stroke=\"#E7E5E0\" stroke-width=\"1\" stroke-dasharray=\"3 3\"/>");
        svg.append("<line x1=\"").append(padLeft).append("\" y1=\"").append(baselineY)
                .append("\" x2=\"").append(padLeft + plotW).append("\" y2=\"").append(baselineY)
                .append("\" stroke=\"#C5C1B9\" stroke-width=\"1\"/>");

        StringBuilder polyline = new StringBuilder();
        StringBuilder dots = new StringBuilder();
        int count = points.size();
        int firstX = 0;
        int lastX = 0;
        for (int i = 0; i < count; i++) {
            GroupedDataPoint pt = points.get(i);
            int x = count == 1 ? padLeft + plotW / 2 : padLeft + (i * plotW) / (count - 1);
            int y = baselineY - (int) Math.round((Math.max(0.0, pt.value()) / safeMax) * plotH);
            if (i == 0) {
                firstX = x;
            }
            lastX = x;
            if (i > 0) {
                polyline.append(' ');
            }
            polyline.append(x).append(',').append(y);
            dots.append("<circle cx=\"").append(x).append("\" cy=\"").append(y)
                    .append("\" r=\"4.5\" fill=\"#FFFFFF\" stroke=\"#0F766E\" stroke-width=\"2.5\"><title>")
                    .append(escapeXml(pt.label() + ": " + formatMetricValue(metric, pt.value())))
                    .append("</title></circle>");
            if (count <= 8 || i == 0 || i == count - 1 || i % Math.max(1, count / 4) == 0) {
                dots.append("<text x=\"").append(x).append("\" y=\"").append(baselineY + 18)
                        .append("\" text-anchor=\"middle\" font-size=\"10\" fill=\"#4B5563\">")
                        .append(escapeXml(truncate(pt.label(), 12)))
                        .append("</text>");
            }
        }
        svg.append("<polygon fill=\"rgba(15,118,110,0.10)\" points=\"")
                .append(firstX).append(',').append(baselineY).append(' ')
                .append(polyline).append(' ')
                .append(lastX).append(',').append(baselineY)
                .append("\"/>");
        svg.append("<polyline fill=\"none\" stroke=\"#0F766E\" stroke-width=\"2.5\" points=\"")
                .append(polyline).append("\"/>");
        svg.append(dots);
        svg.append("</svg>");
        return svg.toString();
    }

    /**
     * Exports a {@link QueryResult} into RFC-4180 CSV format (FR-15).
     */
    public String toCsv(QueryResult result) {
        StringBuilder csv = new StringBuilder();
        if (!result.topTransactions().isEmpty()) {
            csv.append("ID,Keterangan,Kategori,Tipe,Jumlah,Waktu\n");
            for (Transaction tx : result.topTransactions()) {
                csv.append(tx.getId()).append(',')
                        .append(escapeCsv(tx.getDescription())).append(',')
                        .append(escapeCsv(tx.getCategory())).append(',')
                        .append(escapeCsv(tx.getType().label())).append(',')
                        .append(tx.getAmount()).append(',')
                        .append(escapeCsv(financePresenter.formatDateTime(tx.getCreatedAt())))
                        .append('\n');
            }
            return csv.toString();
        }
        if (!result.groupedPoints().isEmpty()) {
            csv.append("Kelompok,Nilai,Jumlah Transaksi\n");
            for (GroupedDataPoint pt : result.groupedPoints()) {
                csv.append(escapeCsv(pt.label())).append(',')
                        .append(Math.round(pt.value())).append(',')
                        .append(pt.transactionCount())
                        .append('\n');
            }
            return csv.toString();
        }
        if (result.comparison() != null) {
            PeriodComparison cmp = result.comparison();
            csv.append("Periode,Rentang,Nilai,Jumlah Transaksi\n");
            csv.append(escapeCsv(cmp.currentPeriod().label())).append(',')
                    .append(escapeCsv(cmp.currentPeriod().from() + " s.d. " + cmp.currentPeriod().to())).append(',')
                    .append(Math.round(cmp.currentValue())).append(',')
                    .append(cmp.currentCount()).append('\n');
            csv.append(escapeCsv(cmp.previousPeriod().label())).append(',')
                    .append(escapeCsv(cmp.previousPeriod().from() + " s.d. " + cmp.previousPeriod().to())).append(',')
                    .append(Math.round(cmp.previousValue())).append(',')
                    .append(cmp.previousCount()).append('\n');
            return csv.toString();
        }
        csv.append("Pertanyaan,Status,Nilai,Jumlah Transaksi\n");
        long val = result.scalarValue() == null ? 0L : Math.round(result.scalarValue());
        csv.append(escapeCsv(result.question())).append(',')
                .append(result.status().name()).append(',')
                .append(val).append(',')
                .append(result.transactionCount()).append('\n');
        return csv.toString();
    }

    private String formatComparisonSummary(QueryMetric metric, PeriodComparison cmp) {
        String currText = formatMetricValue(metric, cmp.currentValue());
        String prevText = formatMetricValue(metric, cmp.previousValue());
        long roundedDiff = Math.round(cmp.difference());
        String diffSign = roundedDiff > 0 ? "+" : (roundedDiff < 0 ? "-" : "");
        String diffText = diffSign + formatMetricValue(metric, Math.abs(roundedDiff));
        String pctText = cmp.percentageChange() == null
                ? " (periode pembanding bernilai 0)"
                : String.format(Locale.US, " (%+.1f%%)", cmp.percentageChange());
        return String.format(
                "%s (%s s.d. %s): %s dibanding %s (%s s.d. %s): %s; selisih %s%s.",
                cmp.currentPeriod().label(),
                cmp.currentPeriod().from(),
                cmp.currentPeriod().to(),
                currText,
                cmp.previousPeriod().label(),
                cmp.previousPeriod().from(),
                cmp.previousPeriod().to(),
                prevText,
                diffText,
                pctText
        );
    }

    private static String formatPeriodRange(QueryPlan plan) {
        if (plan.periods().isEmpty()) {
            return "-";
        }
        DatePeriod first = plan.periods().getFirst();
        return first.label() + " (" + first.from() + " s.d. " + first.to() + ")";
    }

    private static String describeFilters(QueryFilters filters) {
        String typePart = filters.type() == null ? "transaksi" : filters.type().label().toLowerCase(Locale.ROOT);
        if (filters.category() != null) {
            return typePart + " kategori " + filters.category();
        }
        return typePart;
    }

    private static String truncate(String text, int maxLen) {
        return text.length() <= maxLen ? text : text.substring(0, maxLen - 1) + "...";
    }

    private static String escapeXml(String input) {
        return input
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&apos;");
    }

    private static String escapeCsv(String input) {
        String escaped = input.replace("\"", "\"\"");
        if (escaped.contains(",") || escaped.contains("\"") || escaped.contains("\n")) {
            return "\"" + escaped + "\"";
        }
        return escaped;
    }
}
