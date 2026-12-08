package org.delcom.proyek.domain.entity;

/**
 * Single grouped bucket produced by a category, day, month, or type aggregation.
 *
 * @param label            bucket label
 * @param value            computed aggregate value
 * @param transactionCount number of transactions in this bucket
 */
public record GroupedDataPoint(String label, double value, long transactionCount) {
}
