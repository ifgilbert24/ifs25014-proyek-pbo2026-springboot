package org.delcom.proyek.domain.entity;

/**
 * Live dashboard card combining a {@link PinnedInsight} definition with its re-executed {@link QueryResult}.
 */
public record PinnedInsightCard(
        PinnedInsight insight,
        QueryResult result
) {
}
