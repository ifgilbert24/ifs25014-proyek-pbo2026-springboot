package org.delcom.proyek.usecase;

import org.delcom.proyek.adapter.ai.QueryPlanJsonCodec;
import org.delcom.proyek.adapter.presenter.BiAnswerPresenter;
import org.delcom.proyek.domain.entity.AggregateMetricResult;
import org.delcom.proyek.domain.entity.BiConversationTurn;
import org.delcom.proyek.domain.entity.BiPlanContext;
import org.delcom.proyek.domain.entity.BiPlanResponse;
import org.delcom.proyek.domain.entity.DatePeriod;
import org.delcom.proyek.domain.entity.ExecutiveInsight;
import org.delcom.proyek.domain.entity.GroupBy;
import org.delcom.proyek.domain.entity.GroupedDataPoint;
import org.delcom.proyek.domain.entity.NlBiAdminStats;
import org.delcom.proyek.domain.entity.NlQuestionRecord;
import org.delcom.proyek.domain.entity.PeriodComparison;
import org.delcom.proyek.domain.entity.QueryFilters;
import org.delcom.proyek.domain.entity.QueryMetric;
import org.delcom.proyek.domain.entity.QueryPlan;
import org.delcom.proyek.domain.entity.QueryResult;
import org.delcom.proyek.domain.entity.QuestionStatus;
import org.delcom.proyek.domain.entity.Transaction;
import org.delcom.proyek.domain.entity.TransactionCategories;
import org.delcom.proyek.domain.entity.TransactionType;
import org.delcom.proyek.domain.entity.User;
import org.delcom.proyek.domain.exception.DomainException;
import org.delcom.proyek.domain.exception.EntityNotFoundException;
import org.delcom.proyek.domain.exception.ValidationException;
import org.delcom.proyek.domain.repository.IBiPlannerService;
import org.delcom.proyek.domain.repository.INlQuestionRepository;
import org.delcom.proyek.domain.repository.ITransactionAnalyticsRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Orchestrates NL-BI natural-language question answering: input validation, rate limiting,
 * structured query planning, whitelist validation, user-scoped SQL execution, audit logging,
 * question history, feedback ratings, and aggregate admin metrics.
 */
public class NlBiUseCase {

    public static final int MAX_QUESTION_LENGTH = 500;
    private static final int MAX_HISTORY_ITEMS = 50;
    private static final Logger LOGGER = LoggerFactory.getLogger(NlBiUseCase.class);

    private final IBiPlannerService plannerService;
    private final QueryPlanValidator planValidator;
    private final ITransactionAnalyticsRepository analyticsRepository;
    private final INlQuestionRepository questionRepository;
    private final BiAnswerPresenter presenter;
    private final BiRateLimiter rateLimiter;
    private final Clock clock;
    private final Map<String, BiPlanResponse> planCache = new ConcurrentHashMap<>();

    public NlBiUseCase(
            IBiPlannerService plannerService,
            QueryPlanValidator planValidator,
            ITransactionAnalyticsRepository analyticsRepository,
            INlQuestionRepository questionRepository,
            BiAnswerPresenter presenter,
            BiRateLimiter rateLimiter,
            Clock clock
    ) {
        this.plannerService = Objects.requireNonNull(plannerService, "plannerService tidak boleh null");
        this.planValidator = Objects.requireNonNull(planValidator, "planValidator tidak boleh null");
        this.analyticsRepository = Objects.requireNonNull(analyticsRepository, "analyticsRepository tidak boleh null");
        this.questionRepository = Objects.requireNonNull(questionRepository, "questionRepository tidak boleh null");
        this.presenter = Objects.requireNonNull(presenter, "presenter tidak boleh null");
        this.rateLimiter = Objects.requireNonNull(rateLimiter, "rateLimiter tidak boleh null");
        this.clock = Objects.requireNonNull(clock, "clock tidak boleh null");
    }

    /**
     * Answers a standalone NL-BI question for the authenticated user.
     */
    public QueryResult ask(int userId, String question) throws DomainException {
        return ask(userId, question, List.of());
    }

    /**
     * Answers an NL-BI question using optional prior conversation turns for follow-up questions.
     */
    public QueryResult ask(int userId, String question, List<BiConversationTurn> conversationHistory)
            throws DomainException {
        validateUserId(userId);
        String cleanQuestion = validateQuestion(question);
        rateLimiter.checkAndConsume(userId);

        List<BiConversationTurn> safeHistory = conversationHistory == null ? List.of() : conversationHistory;
        LocalDate today = LocalDate.now(clock);
        List<String> categories = collectCategories(userId);
        BiPlanContext context = new BiPlanContext(cleanQuestion, today, clock.getZone(), categories, safeHistory);

        long startNanos = System.nanoTime();
        BiPlanResponse planResponse = null;
        try {
            String cacheKey = buildCacheKey(cleanQuestion, today, categories, safeHistory);
            BiPlanResponse cached = planCache.get(cacheKey);
            if (cached != null) {
                planResponse = cached;
            } else {
                planResponse = plannerService.planQuestion(context);
                planValidator.validate(planResponse.plan());
                planCache.put(cacheKey, planResponse);
            }
            planValidator.validate(planResponse.plan());
        } catch (DomainException ex) {
            long durationMs = elapsedMillis(startNanos);
            String failedModel = planResponse == null ? "planner-error" : planResponse.modelName();
            String failedPlanJson = planResponse == null ? null : planResponse.planJson();
            NlQuestionRecord failedRecord = questionRepository.save(new NlQuestionRecord(
                    0,
                    userId,
                    cleanQuestion,
                    failedPlanJson,
                    QuestionStatus.FAILED,
                    durationMs,
                    failedModel,
                    null,
                    null,
                    LocalDateTime.now(clock)
            ));
            LOGGER.warn("NL-BI query id={} durationMs={} status=FAILED model={}",
                    failedRecord.id(), durationMs, failedModel);
            throw ex;
        }

        QueryPlan plan = planResponse.plan();
        ExecutionOutcome outcome = executePlan(userId, plan);
        long durationMs = elapsedMillis(startNanos);

        String summary = presenter.formatSummary(
                plan,
                outcome.status(),
                outcome.scalarValue(),
                outcome.transactionCount(),
                outcome.comparison(),
                outcome.groupedPoints(),
                outcome.topTransactions()
        );
        String explanation = presenter.formatExplanation(plan, planResponse.modelName());

        NlQuestionRecord saved = questionRepository.save(new NlQuestionRecord(
                0,
                userId,
                cleanQuestion,
                planResponse.planJson(),
                outcome.status(),
                durationMs,
                planResponse.modelName(),
                null,
                null,
                LocalDateTime.now(clock)
        ));
        LOGGER.info("NL-BI query id={} durationMs={} status={} model={}",
                saved.id(), durationMs, outcome.status(), planResponse.modelName());

        return new QueryResult(
                saved.id(),
                cleanQuestion,
                plan,
                planResponse.planJson(),
                planResponse.modelName(),
                outcome.status(),
                durationMs,
                outcome.scalarValue(),
                outcome.transactionCount(),
                outcome.comparison(),
                outcome.groupedPoints(),
                outcome.topTransactions(),
                summary,
                explanation
        );
    }

    /**
     * Re-executes a persisted {@link QueryPlan} JSON for a live dashboard card without logging to history.
     */
    public QueryResult executeSavedPlan(int userId, String questionTitle, String planJson)
            throws DomainException {
        validateUserId(userId);
        long startNanos = System.nanoTime();
        QueryPlan plan = QueryPlanJsonCodec.parse(planJson);
        planValidator.validate(plan);
        ExecutionOutcome outcome = executePlan(userId, plan);
        long durationMs = elapsedMillis(startNanos);

        String summary = presenter.formatSummary(
                plan,
                outcome.status(),
                outcome.scalarValue(),
                outcome.transactionCount(),
                outcome.comparison(),
                outcome.groupedPoints(),
                outcome.topTransactions()
        );
        String explanation = presenter.formatExplanation(plan, "pinned-live");
        return new QueryResult(
                0,
                questionTitle,
                plan,
                planJson,
                "pinned-live",
                outcome.status(),
                durationMs,
                outcome.scalarValue(),
                outcome.transactionCount(),
                outcome.comparison(),
                outcome.groupedPoints(),
                outcome.topTransactions(),
                summary,
                explanation
        );
    }

    /**
     * Computes three proactive executive insights for the user's BI workspace header.
     */
    public List<ExecutiveInsight> computeExecutiveInsights(int userId) throws ValidationException {
        validateUserId(userId);
        LocalDate today = LocalDate.now(clock);
        LocalDate currentStart = today.withDayOfMonth(1);
        DatePeriod currentMonth = new DatePeriod("Bulan Ini", currentStart, today);
        LocalDate prevStart = currentStart.minusMonths(1);
        DatePeriod prevMonth = new DatePeriod("Bulan Lalu", prevStart, currentStart.minusDays(1));

        AggregateMetricResult incCur = analyticsRepository.aggregateScalar(
                userId, QueryMetric.SUM, new QueryFilters(TransactionType.INCOME, null), currentMonth);
        AggregateMetricResult incPrev = analyticsRepository.aggregateScalar(
                userId, QueryMetric.SUM, new QueryFilters(TransactionType.INCOME, null), prevMonth);
        AggregateMetricResult expCur = analyticsRepository.aggregateScalar(
                userId, QueryMetric.SUM, new QueryFilters(TransactionType.EXPENSE, null), currentMonth);
        AggregateMetricResult expPrev = analyticsRepository.aggregateScalar(
                userId, QueryMetric.SUM, new QueryFilters(TransactionType.EXPENSE, null), prevMonth);
        List<GroupedDataPoint> expenseByCategory = analyticsRepository.aggregateGrouped(
                userId, QueryMetric.SUM, new QueryFilters(TransactionType.EXPENSE, null), currentMonth, GroupBy.CATEGORY);

        ExecutiveInsight incomeInsight = buildMonthInsight(
                "Pemasukan Bulan Ini",
                incCur.value(),
                incPrev.value(),
                true,
                "Bandingkan pemasukan bulan ini dengan bulan lalu"
        );
        ExecutiveInsight expenseInsight = buildMonthInsight(
                "Pengeluaran Bulan Ini",
                expCur.value(),
                expPrev.value(),
                false,
                "Bandingkan pengeluaran bulan ini dengan bulan lalu"
        );

        ExecutiveInsight topCategoryInsight;
        if (expenseByCategory.isEmpty()) {
            topCategoryInsight = new ExecutiveInsight(
                    "Kategori Biaya Terbesar",
                    "Belum ada data",
                    "Muat data contoh atau catat transaksi",
                    "neutral",
                    "Pengeluaran per kategori bulan ini"
            );
        } else {
            GroupedDataPoint top = expenseByCategory.getFirst();
            double share = (top.value() / Math.max(1.0, expCur.value())) * 100.0;
            String delta = String.format(
                    Locale.US,
                    "%.0f%% dari total (%s)",
                    share,
                    presenter.formatMetricValue(QueryMetric.SUM, top.value())
            );
            topCategoryInsight = new ExecutiveInsight(
                    "Kategori Biaya Terbesar",
                    top.label(),
                    delta,
                    "neutral",
                    "Pengeluaran per kategori bulan ini"
            );
        }

        return List.of(incomeInsight, expenseInsight, topCategoryInsight);
    }

    private ExecutiveInsight buildMonthInsight(
            String label,
            double current,
            double previous,
            boolean higherIsPositive,
            String drillDownQuestion
    ) {
        String formattedValue = presenter.formatMetricValue(QueryMetric.SUM, current);
        String deltaText;
        String tone;
        if (previous == 0.0) {
            deltaText = "Belum ada pembanding bulan lalu";
            tone = "neutral";
        } else {
            double pct = ((current - previous) / previous) * 100.0;
            deltaText = String.format(Locale.US, "%+.1f%% vs bulan lalu", pct);
            if (current == previous) {
                tone = "neutral";
            } else {
                boolean up = current > previous;
                tone = up == higherIsPositive ? "positive" : "negative";
            }
        }
        return new ExecutiveInsight(label, formattedValue, deltaText, tone, drillDownQuestion);
    }

    /**
     * Returns five ready-to-click example questions tailored to the user's categories.
     */
    public List<String> suggestExampleQuestions(int userId) throws ValidationException {
        validateUserId(userId);
        List<String> userCategories = analyticsRepository.findDistinctCategories(userId);
        String highlightedCategory = userCategories.stream()
                .filter(cat -> !TransactionCategories.DEFAULT_CATEGORY.equalsIgnoreCase(cat))
                .findFirst()
                .orElse("Makanan");

        return List.of(
                "Berapa total pengeluaran " + highlightedCategory.toLowerCase(Locale.ROOT) + " bulan ini?",
                "Bandingkan pengeluaran bulan ini dengan bulan lalu",
                "5 pengeluaran terbesar bulan ini apa saja?",
                "Pengeluaran per kategori bulan ini",
                "Tren pengeluaran bulanan"
        );
    }

    /**
     * Lists the authenticated user's own NL-BI question history.
     */
    public List<NlQuestionRecord> listHistory(int userId) throws ValidationException {
        validateUserId(userId);
        return questionRepository.findByUserId(userId, MAX_HISTORY_ITEMS);
    }

    /**
     * Deletes a question history item owned by {@code userId}.
     */
    public void deleteHistoryItem(int userId, int questionId)
            throws ValidationException, EntityNotFoundException {
        validateUserId(userId);
        if (questionId <= 0) {
            throw new ValidationException("ID riwayat pertanyaan tidak valid.");
        }
        if (!questionRepository.deleteByIdAndUserId(questionId, userId)) {
            throw new EntityNotFoundException("Riwayat pertanyaan tidak ditemukan.");
        }
    }

    /**
     * Records thumbs-up (1) or thumbs-down (-1) feedback and an optional comment for an answered question.
     */
    public void submitFeedback(int userId, int questionId, int rating, String comment)
            throws ValidationException, EntityNotFoundException {
        validateUserId(userId);
        if (questionId <= 0) {
            throw new ValidationException("ID pertanyaan tidak valid.");
        }
        if (rating != 1 && rating != -1) {
            throw new ValidationException("Penilaian harus bernilai 1 (berguna) atau -1 (kurang tepat).");
        }
        String cleanComment = normalizeFeedbackComment(comment);
        if (!questionRepository.updateRating(questionId, userId, rating, cleanComment)) {
            throw new EntityNotFoundException("Pertanyaan tidak ditemukan.");
        }
    }

    /**
     * Returns aggregate NL-BI metrics for administrator accounts without exposing user transaction or question text.
     */
    public NlBiAdminStats getAdminStats(User requester) throws ValidationException {
        if (requester == null || !requester.isAdmin()) {
            throw new ValidationException("Hanya administrator yang dapat mengakses dasbor analitik NL-BI.");
        }
        return questionRepository.computeAdminStats();
    }

    private ExecutionOutcome executePlan(int userId, QueryPlan plan) {
        return switch (plan.intent()) {
            case CLARIFY -> new ExecutionOutcome(
                    QuestionStatus.CLARIFY, null, 0L, null, List.of(), List.of()
            );
            case OUT_OF_SCOPE -> new ExecutionOutcome(
                    QuestionStatus.OUT_OF_SCOPE, null, 0L, null, List.of(), List.of()
            );
            case COMPARE_PERIODS -> {
                DatePeriod currentPeriod = plan.periods().get(0);
                DatePeriod previousPeriod = plan.periods().get(1);
                AggregateMetricResult current = analyticsRepository.aggregateScalar(
                        userId, plan.metric(), plan.filters(), currentPeriod);
                AggregateMetricResult previous = analyticsRepository.aggregateScalar(
                        userId, plan.metric(), plan.filters(), previousPeriod);
                double diff = current.value() - previous.value();
                Double pctChange = previous.value() == 0.0
                        ? null
                        : ((current.value() - previous.value()) / previous.value()) * 100.0;
                PeriodComparison comparison = new PeriodComparison(
                        currentPeriod,
                        current.value(),
                        current.transactionCount(),
                        previousPeriod,
                        previous.value(),
                        previous.transactionCount(),
                        diff,
                        pctChange
                );
                long totalCount = current.transactionCount() + previous.transactionCount();
                QuestionStatus status = totalCount == 0 ? QuestionStatus.EMPTY : QuestionStatus.SUCCESS;
                yield new ExecutionOutcome(status, null, totalCount, comparison, List.of(), List.of());
            }
            case TOP_N -> {
                List<Transaction> topTxs = analyticsRepository.findTopTransactions(
                        userId, plan.filters(), plan.periods().getFirst(), plan.limit());
                QuestionStatus status = topTxs.isEmpty() ? QuestionStatus.EMPTY : QuestionStatus.SUCCESS;
                yield new ExecutionOutcome(status, null, topTxs.size(), null, List.of(), topTxs);
            }
            case TREND -> {
                List<GroupedDataPoint> points = analyticsRepository.aggregateGrouped(
                        userId, plan.metric(), plan.filters(), plan.periods().getFirst(), plan.groupBy());
                long count = points.stream().mapToLong(GroupedDataPoint::transactionCount).sum();
                QuestionStatus status = points.isEmpty() ? QuestionStatus.EMPTY : QuestionStatus.SUCCESS;
                yield new ExecutionOutcome(status, null, count, null, points, List.of());
            }
            case AGGREGATE -> {
                DatePeriod period = plan.periods().getFirst();
                if (plan.groupBy() == GroupBy.NONE) {
                    AggregateMetricResult scalar = analyticsRepository.aggregateScalar(
                            userId, plan.metric(), plan.filters(), period);
                    QuestionStatus status = scalar.transactionCount() == 0
                            ? QuestionStatus.EMPTY
                            : QuestionStatus.SUCCESS;
                    yield new ExecutionOutcome(
                            status, scalar.value(), scalar.transactionCount(), null, List.of(), List.of()
                    );
                }
                List<GroupedDataPoint> points = analyticsRepository.aggregateGrouped(
                        userId, plan.metric(), plan.filters(), period, plan.groupBy());
                long count = points.stream().mapToLong(GroupedDataPoint::transactionCount).sum();
                QuestionStatus status = points.isEmpty() ? QuestionStatus.EMPTY : QuestionStatus.SUCCESS;
                yield new ExecutionOutcome(status, null, count, null, points, List.of());
            }
        };
    }

    private List<String> collectCategories(int userId) {
        Set<String> combined = new LinkedHashSet<>(analyticsRepository.findDistinctCategories(userId));
        combined.addAll(TransactionCategories.DEFAULTS);
        return List.copyOf(combined);
    }

    private static String buildCacheKey(
            String question,
            LocalDate today,
            List<String> categories,
            List<BiConversationTurn> history
    ) {
        StringBuilder sb = new StringBuilder();
        sb.append(question.toLowerCase(Locale.ROOT))
                .append('|').append(today)
                .append('|').append(String.join(",", categories));
        for (BiConversationTurn turn : history) {
            sb.append('|').append(turn.question().toLowerCase(Locale.ROOT));
        }
        return sb.toString();
    }

    private static long elapsedMillis(long startNanos) {
        return Math.max(1L, (System.nanoTime() - startNanos) / 1_000_000L);
    }

    private static void validateUserId(int userId) throws ValidationException {
        if (userId <= 0) {
            throw new ValidationException("ID pengguna tidak valid.");
        }
    }

    private static String validateQuestion(String question) throws ValidationException {
        String trimmed = question == null ? "" : question.trim();
        if (trimmed.isEmpty()) {
            throw new ValidationException("Pertanyaan tidak boleh kosong.");
        }
        if (trimmed.length() > MAX_QUESTION_LENGTH) {
            throw new ValidationException("Panjang pertanyaan maksimal " + MAX_QUESTION_LENGTH + " karakter.");
        }
        return trimmed;
    }

    private static String normalizeFeedbackComment(String comment) {
        if (comment == null || comment.isBlank()) {
            return null;
        }
        String trimmed = comment.trim();
        return trimmed.length() > MAX_QUESTION_LENGTH
                ? trimmed.substring(0, MAX_QUESTION_LENGTH)
                : trimmed;
    }

    private record ExecutionOutcome(
            QuestionStatus status,
            Double scalarValue,
            long transactionCount,
            PeriodComparison comparison,
            List<GroupedDataPoint> groupedPoints,
            List<Transaction> topTransactions
    ) {
    }
}
