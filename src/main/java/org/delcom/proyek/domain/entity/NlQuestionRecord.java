package org.delcom.proyek.domain.entity;

import java.time.LocalDateTime;

/**
 * Persisted audit and history entry for a user's NL-BI question.
 */
public record NlQuestionRecord(
        int id,
        int userId,
        String question,
        String planJson,
        QuestionStatus status,
        long durationMs,
        String model,
        Integer rating,
        String feedbackComment,
        LocalDateTime createdAt
) {
}
