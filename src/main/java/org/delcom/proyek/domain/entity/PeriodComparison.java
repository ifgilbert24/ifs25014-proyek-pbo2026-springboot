package org.delcom.proyek.domain.entity;

/**
 * Comparison result between two date periods, including absolute difference and percentage change.
 */
public record PeriodComparison(
        DatePeriod currentPeriod,
        double currentValue,
        long currentCount,
        DatePeriod previousPeriod,
        double previousValue,
        long previousCount,
        double difference,
        Double percentageChange
) {
}
