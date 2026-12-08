package org.delcom.proyek.domain.entity;

/**
 * Proactive summary metric shown at the top of the NL-BI analytics workspace.
 */
public record ExecutiveInsight(
        String label,
        String value,
        String deltaText,
        String tone,
        String drillDownQuestion
) {
}
