package org.delcom.proyek.adapter.ai;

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
import org.delcom.proyek.domain.entity.TransactionCategories;
import org.delcom.proyek.domain.entity.TransactionType;
import org.delcom.proyek.domain.exception.DomainException;
import org.delcom.proyek.domain.exception.ValidationException;
import org.delcom.proyek.domain.repository.IBiPlannerService;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.Month;
import java.time.format.TextStyle;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Deterministic rule-based NL-BI planner supporting Indonesian and English analytical queries,
 * relative date expressions, conversational follow-ups, ambiguity detection, and out-of-scope guards.
 */
public class InMemoryBiPlanner implements IBiPlannerService {

    public static final String MODEL_NAME = "in-memory-bi-planner";

    private static final Locale ID_LOCALE = Locale.forLanguageTag("id-ID");

    private static final Pattern TOP_N_PATTERN = Pattern.compile(
            "(?:top|terbesar|tertinggi|teratas|peringkat)\\s+(\\d{1,2})|(\\d{1,2})\\s+(?:pengeluaran|pemasukan|transaksi)"
    );
    private static final Pattern LAST_N_DAYS_PATTERN = Pattern.compile("(\\d{1,3})\\s+(?:hari|days?)\\s+(?:terakhir|last)");
    private static final Pattern LAST_N_MONTHS_PATTERN = Pattern.compile("(\\d{1,2})\\s+(?:bulan|months?)\\s+(?:terakhir|last)");

    private static final Map<String, Month> MONTH_ALIASES = Map.ofEntries(
            Map.entry("januari", Month.JANUARY), Map.entry("january", Month.JANUARY),
            Map.entry("februari", Month.FEBRUARY), Map.entry("february", Month.FEBRUARY),
            Map.entry("maret", Month.MARCH), Map.entry("march", Month.MARCH),
            Map.entry("april", Month.APRIL),
            Map.entry("mei", Month.MAY), Map.entry("may", Month.MAY),
            Map.entry("juni", Month.JUNE), Map.entry("june", Month.JUNE),
            Map.entry("juli", Month.JULY), Map.entry("july", Month.JULY),
            Map.entry("agustus", Month.AUGUST), Map.entry("august", Month.AUGUST),
            Map.entry("september", Month.SEPTEMBER),
            Map.entry("oktober", Month.OCTOBER), Map.entry("october", Month.OCTOBER),
            Map.entry("november", Month.NOVEMBER),
            Map.entry("desember", Month.DECEMBER), Map.entry("december", Month.DECEMBER)
    );

    private static final Map<String, String> CATEGORY_SYNONYMS = Map.ofEntries(
            Map.entry("makan", "Makanan"),
            Map.entry("makanan", "Makanan"),
            Map.entry("kuliner", "Makanan"),
            Map.entry("food", "Makanan"),
            Map.entry("transport", "Transport"),
            Map.entry("transportasi", "Transport"),
            Map.entry("bensin", "Transport"),
            Map.entry("ojek", "Transport"),
            Map.entry("tagihan", "Tagihan"),
            Map.entry("listrik", "Tagihan"),
            Map.entry("internet", "Tagihan"),
            Map.entry("bill", "Tagihan"),
            Map.entry("belanja", "Belanja"),
            Map.entry("shopping", "Belanja"),
            Map.entry("kesehatan", "Kesehatan"),
            Map.entry("obat", "Kesehatan"),
            Map.entry("health", "Kesehatan"),
            Map.entry("hiburan", "Hiburan"),
            Map.entry("entertainment", "Hiburan"),
            Map.entry("pendidikan", "Pendidikan"),
            Map.entry("education", "Pendidikan"),
            Map.entry("gaji", "Gaji"),
            Map.entry("salary", "Gaji"),
            Map.entry("bisnis", "Bisnis"),
            Map.entry("business", "Bisnis"),
            Map.entry("lainnya", "Lainnya"),
            Map.entry("tanpa kategori", TransactionCategories.DEFAULT_CATEGORY)
    );

    @Override
    public BiPlanResponse planQuestion(BiPlanContext context) throws DomainException {
        if (context == null || context.question() == null || context.question().isBlank()) {
            throw new ValidationException("Pertanyaan tidak boleh kosong.");
        }

        String rawQuestion = context.question().trim();
        String lower = rawQuestion.toLowerCase(Locale.ROOT);
        LocalDate today = context.today() != null ? context.today() : LocalDate.now();

        QueryPlan plan = buildPlan(lower, today, context);
        return new BiPlanResponse(plan, QueryPlanJsonCodec.toJson(plan), MODEL_NAME);
    }

    private QueryPlan buildPlan(String lower, LocalDate today, BiPlanContext context) {
        if (isOutOfScope(lower)) {
            return new QueryPlan(
                    QueryIntent.OUT_OF_SCOPE,
                    QueryMetric.SUM,
                    QueryFilters.NONE,
                    List.of(),
                    GroupBy.NONE,
                    null,
                    ChartType.NUMBER,
                    "Maaf, saya hanya dapat membantu menganalisis data transaksi pribadi Anda secara baca-saja (read-only) dan tidak melayani perubahan data, analisis lintas pengguna, atau saran investasi/pajak.",
                    List.of()
            );
        }

        QueryPlan followUp = tryBuildFollowUpPlan(lower, today, context);
        if (followUp != null) {
            return followUp;
        }

        if (isAmbiguous(lower)) {
            return buildClarificationPlan(lower);
        }

        QueryFilters filters = resolveFilters(lower, context.availableCategories());
        QueryMetric metric = resolveMetric(lower);

        if (isCompareIntent(lower)) {
            List<DatePeriod> periods = resolveComparisonPeriods(lower, today);
            return new QueryPlan(
                    QueryIntent.COMPARE_PERIODS,
                    metric,
                    filters,
                    periods,
                    GroupBy.NONE,
                    null,
                    ChartType.BAR,
                    null,
                    List.of()
            );
        }

        if (isTopNIntent(lower)) {
            int limit = extractTopLimit(lower);
            DatePeriod period = resolveSinglePeriod(lower, today);
            return new QueryPlan(
                    QueryIntent.TOP_N,
                    QueryMetric.MAX,
                    filters,
                    List.of(period),
                    GroupBy.NONE,
                    limit,
                    ChartType.TABLE,
                    null,
                    List.of()
            );
        }

        if (isTrendIntent(lower)) {
            GroupBy trendGroup = isDailyTrend(lower) ? GroupBy.DAY : GroupBy.MONTH;
            DatePeriod period = resolveTrendPeriod(lower, today, trendGroup);
            return new QueryPlan(
                    QueryIntent.TREND,
                    metric,
                    filters,
                    List.of(period),
                    trendGroup,
                    null,
                    ChartType.LINE,
                    null,
                    List.of()
            );
        }

        GroupBy groupBy = resolveAggregateGroupBy(lower);
        DatePeriod period = resolveSinglePeriod(lower, today);
        ChartType chart = groupBy == GroupBy.NONE ? ChartType.NUMBER : ChartType.BAR;
        return new QueryPlan(
                QueryIntent.AGGREGATE,
                metric,
                filters,
                List.of(period),
                groupBy,
                null,
                chart,
                null,
                List.of()
        );
    }

    private QueryPlan tryBuildFollowUpPlan(String lower, LocalDate today, BiPlanContext context) {
        if (context.conversationHistory().isEmpty()) {
            return null;
        }
        BiConversationTurn lastTurn = context.conversationHistory().getLast();
        QueryPlan prev = lastTurn.plan();
        if (prev.intent() == QueryIntent.CLARIFY || prev.intent() == QueryIntent.OUT_OF_SCOPE) {
            return null;
        }

        boolean mentionsFollowUpCompare = containsAny(lower,
                "bandingkan dengan bulan lalu", "dibanding bulan lalu", "compare with last month",
                "bandingkan dengan minggu lalu", "dibanding minggu lalu");
        if (mentionsFollowUpCompare && !prev.periods().isEmpty()) {
            DatePeriod basePeriod = prev.periods().getFirst();
            boolean weekly = lower.contains("minggu");
            DatePeriod compareTo = weekly ? previousWeek(today) : previousMonth(basePeriod.from());
            return new QueryPlan(
                    QueryIntent.COMPARE_PERIODS,
                    prev.metric(),
                    prev.filters(),
                    List.of(basePeriod, compareTo),
                    GroupBy.NONE,
                    null,
                    ChartType.BAR,
                    null,
                    List.of()
            );
        }

        boolean mentionsSwitch = containsAny(lower, "kalau ", "bagaimana dengan ", "gimana kalau ", "what about ");
        if (mentionsSwitch && !prev.periods().isEmpty()) {
            QueryFilters updatedFilters = resolveFilters(lower, context.availableCategories());
            TransactionType mergedType = updatedFilters.type() != null ? updatedFilters.type() : prev.filters().type();
            String mergedCategory = updatedFilters.category() != null
                    ? updatedFilters.category()
                    : prev.filters().category();
            return new QueryPlan(
                    prev.intent(),
                    prev.metric(),
                    new QueryFilters(mergedType, mergedCategory),
                    prev.periods(),
                    prev.groupBy(),
                    prev.limit(),
                    prev.chart(),
                    null,
                    List.of()
            );
        }

        return null;
    }

    private static boolean isOutOfScope(String lower) {
        return containsAny(lower,
                "hapus transaksi", "hapus data", "ubah transaksi", "edit transaksi", "tambah transaksi",
                "delete ", "insert ", "update ", "drop table",
                "investasi", "saham", "crypto", "kripto", "pajak", "tax advice",
                "pengguna lain", "user lain", "orang lain", "semua pengguna", "semua user", "cuaca");
    }

    private static boolean isAmbiguous(String lower) {
        String cleaned = lower.replace("?", "").replace("!", "").trim();
        return Set.of("pengeluaran", "pemasukan", "uang saya", "keuangan", "laporan", "analisis", "data saya", "saldo")
                .contains(cleaned);
    }

    private static QueryPlan buildClarificationPlan(String lower) {
        boolean income = lower.contains("pemasukan");
        String subject = income ? "pemasukan" : "pengeluaran";
        List<String> suggestions = List.of(
                "Total " + subject + " bulan ini",
                capitalize(subject) + " per kategori bulan ini",
                "5 " + subject + " terbesar bulan ini"
        );
        return new QueryPlan(
                QueryIntent.CLARIFY,
                QueryMetric.SUM,
                QueryFilters.NONE,
                List.of(),
                GroupBy.NONE,
                null,
                ChartType.NUMBER,
                "Pertanyaan Anda masih cukup umum. Pilihan mana yang Anda maksud?",
                suggestions
        );
    }

    private static boolean isCompareIntent(String lower) {
        return containsAny(lower, "bandingkan", "dibanding", "perbandingan", " vs ", "versus", "compare");
    }

    private static boolean isTopNIntent(String lower) {
        if (containsAny(lower, "rata-rata", "rata rata", "average", "avg")) {
            return false;
        }
        return containsAny(lower, "teratas", "top ", "peringkat", "paling besar", "largest", "biggest", "highest")
                || (containsAny(lower, "terbesar", "tertinggi")
                && containsAny(lower, "apa saja", "daftar", "list", "transaksi", "pengeluaran", "pemasukan")
                && !containsAny(lower, "nilai maksimal", "maksimum", "paling tinggi satu"));
    }

    private static boolean isTrendIntent(String lower) {
        return containsAny(lower, "tren", "trend", "perkembangan", "grafik", "harian", "per hari",
                "bulanan", "per bulan", "daily", "monthly");
    }

    private static boolean isDailyTrend(String lower) {
        return containsAny(lower, "harian", "per hari", "daily", "hari terakhir", "minggu");
    }

    private static GroupBy resolveAggregateGroupBy(String lower) {
        if (containsAny(lower, "per kategori", "berdasarkan kategori", "tiap kategori", "setiap kategori",
                "ke mana uang", "kemana uang", "distribusi", "by category", "per category")) {
            return GroupBy.CATEGORY;
        }
        if (containsAny(lower, "per tipe", "pemasukan dan pengeluaran", "pemasukan vs pengeluaran", "by type")) {
            return GroupBy.TYPE;
        }
        return GroupBy.NONE;
    }

    private static QueryMetric resolveMetric(String lower) {
        if (containsAny(lower, "rata-rata", "rata rata", "rerata", "average", "avg")) {
            return QueryMetric.AVG;
        }
        if (containsAny(lower, "berapa kali", "jumlah transaksi", "frekuensi", "hitung transaksi", "count")) {
            return QueryMetric.COUNT;
        }
        if (containsAny(lower, "terkecil", "paling kecil", "minimum", "minimal", "smallest", "min ")) {
            return QueryMetric.MIN;
        }
        if (containsAny(lower, "maksimal", "maksimum", "maximum", "max ")) {
            return QueryMetric.MAX;
        }
        return QueryMetric.SUM;
    }

    private static QueryFilters resolveFilters(String lower, List<String> availableCategories) {
        TransactionType type = null;
        boolean mentionsIncome = containsAny(lower, "pemasukan", "pendapatan", "income", "gaji");
        boolean mentionsExpense = containsAny(lower, "pengeluaran", "belanja", "biaya", "keluar", "expense", "makan");
        if (mentionsIncome && !mentionsExpense) {
            type = TransactionType.INCOME;
        } else if (mentionsExpense && !mentionsIncome) {
            type = TransactionType.EXPENSE;
        }

        String matchedCategory = null;
        Set<String> allCategories = new LinkedHashSet<>(availableCategories);
        allCategories.addAll(TransactionCategories.DEFAULTS);
        for (String cat : allCategories) {
            if (!TransactionCategories.DEFAULT_CATEGORY.equalsIgnoreCase(cat)
                    && lower.contains(cat.toLowerCase(Locale.ROOT))) {
                matchedCategory = cat;
                break;
            }
        }
        if (matchedCategory == null) {
            for (Map.Entry<String, String> entry : CATEGORY_SYNONYMS.entrySet()) {
                if (lower.contains(entry.getKey())) {
                    matchedCategory = entry.getValue();
                    break;
                }
            }
        }
        return new QueryFilters(type, matchedCategory);
    }

    private static int extractTopLimit(String lower) {
        Matcher m = TOP_N_PATTERN.matcher(lower);
        if (m.find()) {
            String group = m.group(1) != null ? m.group(1) : m.group(2);
            int parsed = Integer.parseInt(group);
            return Math.min(Math.max(parsed, 1), 50);
        }
        return 5;
    }

    private static List<DatePeriod> resolveComparisonPeriods(String lower, LocalDate today) {
        List<Month> mentionedMonths = extractMentionedMonths(lower);
        if (mentionedMonths.size() >= 2) {
            DatePeriod first = monthPeriod(mentionedMonths.get(0), today);
            DatePeriod second = monthPeriod(mentionedMonths.get(1), today);
            return List.of(second, first);
        }
        if (containsAny(lower, "minggu ini", "minggu lalu", "this week", "last week")) {
            return List.of(currentWeek(today), previousWeek(today));
        }
        if (containsAny(lower, "tahun ini", "tahun lalu", "this year", "last year")) {
            return List.of(currentYear(today), previousYear(today));
        }
        return List.of(currentMonth(today), previousMonth(today));
    }

    private static DatePeriod resolveTrendPeriod(String lower, LocalDate today, GroupBy trendGroup) {
        if (containsAny(lower, "hari ini", "kemarin", "minggu ini", "minggu lalu", "bulan ini", "bulan lalu",
                "hari terakhir", "bulan terakhir", "tahun ini", "tahun lalu")
                || !extractMentionedMonths(lower).isEmpty()) {
            return resolveSinglePeriod(lower, today);
        }
        if (trendGroup == GroupBy.DAY) {
            LocalDate from = today.minusDays(29);
            return new DatePeriod("30 hari terakhir", from, today);
        }
        LocalDate from = today.minusMonths(5).withDayOfMonth(1);
        return new DatePeriod("6 bulan terakhir", from, today);
    }

    private static DatePeriod resolveSinglePeriod(String lower, LocalDate today) {
        Matcher daysMatcher = LAST_N_DAYS_PATTERN.matcher(lower);
        if (daysMatcher.find()) {
            int days = Math.min(Math.max(Integer.parseInt(daysMatcher.group(1)), 1), 365);
            return new DatePeriod(days + " hari terakhir", today.minusDays(days - 1L), today);
        }

        Matcher monthsMatcher = LAST_N_MONTHS_PATTERN.matcher(lower);
        if (monthsMatcher.find()) {
            int months = Math.min(Math.max(Integer.parseInt(monthsMatcher.group(1)), 1), 36);
            LocalDate from = today.minusMonths(months - 1L).withDayOfMonth(1);
            return new DatePeriod(months + " bulan terakhir", from, today);
        }

        if (containsAny(lower, "hari ini", "today")) {
            return new DatePeriod("Hari ini", today, today);
        }
        if (containsAny(lower, "kemarin", "yesterday")) {
            LocalDate yesterday = today.minusDays(1);
            return new DatePeriod("Kemarin", yesterday, yesterday);
        }
        if (containsAny(lower, "minggu lalu", "pekan lalu", "last week")) {
            return previousWeek(today);
        }
        if (containsAny(lower, "minggu ini", "pekan ini", "this week")) {
            return currentWeek(today);
        }
        if (containsAny(lower, "bulan lalu", "last month")) {
            return previousMonth(today);
        }
        if (containsAny(lower, "tahun lalu", "last year")) {
            return previousYear(today);
        }
        if (containsAny(lower, "tahun ini", "this year")) {
            return currentYear(today);
        }

        List<Month> mentionedMonths = extractMentionedMonths(lower);
        if (!mentionedMonths.isEmpty()) {
            return monthPeriod(mentionedMonths.getFirst(), today);
        }
        return currentMonth(today);
    }

    private static List<Month> extractMentionedMonths(String lower) {
        List<Month> found = new ArrayList<>();
        String[] tokens = lower.replaceAll("[^a-z0-9\\s]", " ").split("\\s+");
        for (String token : tokens) {
            Month m = MONTH_ALIASES.get(token);
            if (m != null && !found.contains(m)) {
                found.add(m);
            }
        }
        return found;
    }

    private static DatePeriod currentWeek(LocalDate today) {
        LocalDate start = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        return new DatePeriod("Minggu ini", start, today);
    }

    private static DatePeriod previousWeek(LocalDate today) {
        LocalDate end = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusDays(1);
        LocalDate start = end.minusDays(6);
        return new DatePeriod("Minggu lalu", start, end);
    }

    private static DatePeriod currentMonth(LocalDate today) {
        return new DatePeriod("Bulan ini", today.withDayOfMonth(1), today.withDayOfMonth(today.lengthOfMonth()));
    }

    private static DatePeriod previousMonth(LocalDate reference) {
        LocalDate prev = reference.minusMonths(1);
        return new DatePeriod("Bulan lalu", prev.withDayOfMonth(1), prev.withDayOfMonth(prev.lengthOfMonth()));
    }

    private static DatePeriod currentYear(LocalDate today) {
        return new DatePeriod("Tahun ini", LocalDate.of(today.getYear(), 1, 1), LocalDate.of(today.getYear(), 12, 31));
    }

    private static DatePeriod previousYear(LocalDate today) {
        int year = today.getYear() - 1;
        return new DatePeriod("Tahun lalu", LocalDate.of(year, 1, 1), LocalDate.of(year, 12, 31));
    }

    private static DatePeriod monthPeriod(Month month, LocalDate today) {
        int year = month.getValue() > today.getMonthValue() ? today.getYear() - 1 : today.getYear();
        LocalDate first = LocalDate.of(year, month, 1);
        LocalDate last = first.withDayOfMonth(first.lengthOfMonth());
        String label = month.getDisplayName(TextStyle.FULL, ID_LOCALE) + " " + year;
        return new DatePeriod(label, first, last);
    }

    private static boolean containsAny(String text, String... keywords) {
        for (String keyword : keywords) {
            if (text.contains(keyword)) {
                return true;
            }
        }
        return false;
    }

    private static String capitalize(String value) {
        return Character.toUpperCase(value.charAt(0)) + value.substring(1);
    }
}
