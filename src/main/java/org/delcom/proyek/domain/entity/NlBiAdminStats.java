package org.delcom.proyek.domain.entity;

import java.util.Map;

/**
 * Aggregate NL-BI usage and quality statistics for administrators without exposing transaction or question contents.
 */
public record NlBiAdminStats(
        long totalQuestions,
        long successCount,
        long emptyCount,
        long clarifyCount,
        long outOfScopeCount,
        long failedCount,
        double failureRatePercent,
        double averageDurationMs,
        long p95DurationMs,
        long ratedCount,
        long positiveRatingCount,
        double positiveRatingRatePercent,
        Map<String, Long> countByModel
) {

    public NlBiAdminStats {
        countByModel = countByModel == null ? Map.of() : Map.copyOf(countByModel);
    }
}
