package org.delcom.proyek.domain.entity;

import java.time.LocalDateTime;

/**
 * Immutable persisted NL-BI insight pinned to a user's analytics dashboard.
 */
public record PinnedInsight(
        int id,
        int userId,
        String title,
        String question,
        String planJson,
        LocalDateTime createdAt
) {
}
