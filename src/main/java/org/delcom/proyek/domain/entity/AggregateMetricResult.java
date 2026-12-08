package org.delcom.proyek.domain.entity;

/**
 * Result of a scalar aggregation over user-owned transactions.
 *
 * @param value            computed scalar value (sum, avg, count, min, or max)
 * @param transactionCount number of matching transactions
 */
public record AggregateMetricResult(double value, long transactionCount) {
}
