package org.delcom.proyek.usecase;

import org.delcom.proyek.adapter.ai.QueryPlanJsonCodec;
import org.delcom.proyek.domain.entity.PinnedInsight;
import org.delcom.proyek.domain.entity.PinnedInsightCard;
import org.delcom.proyek.domain.entity.QueryIntent;
import org.delcom.proyek.domain.entity.QueryPlan;
import org.delcom.proyek.domain.entity.QueryResult;
import org.delcom.proyek.domain.exception.DomainException;
import org.delcom.proyek.domain.exception.EntityNotFoundException;
import org.delcom.proyek.domain.exception.ValidationException;
import org.delcom.proyek.domain.repository.IPinnedInsightRepository;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Manages live pinned NL-BI insights on a user's analytics dashboard.
 */
public class PinnedInsightUseCase {

    private static final int MAX_TITLE_LENGTH = 200;

    private final IPinnedInsightRepository pinnedInsightRepository;
    private final NlBiUseCase nlBiUseCase;
    private final QueryPlanValidator planValidator;
    private final Clock clock;

    public PinnedInsightUseCase(
            IPinnedInsightRepository pinnedInsightRepository,
            NlBiUseCase nlBiUseCase,
            QueryPlanValidator planValidator,
            Clock clock
    ) {
        this.pinnedInsightRepository = Objects.requireNonNull(
                pinnedInsightRepository, "pinnedInsightRepository tidak boleh null");
        this.nlBiUseCase = Objects.requireNonNull(nlBiUseCase, "nlBiUseCase tidak boleh null");
        this.planValidator = Objects.requireNonNull(planValidator, "planValidator tidak boleh null");
        this.clock = Objects.requireNonNull(clock, "clock tidak boleh null");
    }

    /**
     * Validates and pins an executable NL-BI query plan onto the user's live dashboard.
     */
    public PinnedInsight pin(int userId, String title, String question, String planJson) throws DomainException {
        validateUserId(userId);
        String cleanTitle = normalizeRequired(title, "Judul kartu dashboard wajib diisi.", MAX_TITLE_LENGTH);
        String cleanQuestion = normalizeRequired(question, "Pertanyaan wajib diisi.", NlBiUseCase.MAX_QUESTION_LENGTH);

        QueryPlan plan = QueryPlanJsonCodec.parse(planJson);
        planValidator.validate(plan);
        if (plan.intent() == QueryIntent.CLARIFY || plan.intent() == QueryIntent.OUT_OF_SCOPE) {
            throw new ValidationException("Hanya hasil analisis berbasis data yang dapat disematkan ke dashboard.");
        }

        PinnedInsight draft = new PinnedInsight(0, userId, cleanTitle, cleanQuestion, planJson, LocalDateTime.now(clock));
        return pinnedInsightRepository.save(draft);
    }

    /**
     * Loads and re-executes all pinned insights for {@code userId}, skipping any corrupted plans safely.
     */
    public List<PinnedInsightCard> loadLiveDashboard(int userId) throws ValidationException {
        validateUserId(userId);
        List<PinnedInsight> saved = pinnedInsightRepository.findByUserId(userId);
        List<PinnedInsightCard> cards = new ArrayList<>(saved.size());
        for (PinnedInsight insight : saved) {
            try {
                QueryResult result = nlBiUseCase.executeSavedPlan(userId, insight.question(), insight.planJson());
                cards.add(new PinnedInsightCard(insight, result));
            } catch (DomainException ignored) {
                // Skip invalid legacy/corrupted insight plans without breaking the rest of the dashboard.
            }
        }
        return cards;
    }

    /**
     * Removes a pinned insight owned by {@code userId}.
     */
    public void unpin(int userId, int insightId) throws ValidationException, EntityNotFoundException {
        validateUserId(userId);
        if (insightId <= 0) {
            throw new ValidationException("ID kartu dashboard tidak valid.");
        }
        if (!pinnedInsightRepository.deleteByIdAndUserId(insightId, userId)) {
            throw new EntityNotFoundException("Kartu dashboard tidak ditemukan.");
        }
    }

    private static void validateUserId(int userId) throws ValidationException {
        if (userId <= 0) {
            throw new ValidationException("ID pengguna tidak valid.");
        }
    }

    private static String normalizeRequired(String value, String errorMessage, int maxLength) throws ValidationException {
        String trimmed = value == null ? "" : value.trim();
        if (trimmed.isEmpty()) {
            throw new ValidationException(errorMessage);
        }
        return trimmed.length() > maxLength ? trimmed.substring(0, maxLength) : trimmed;
    }
}
