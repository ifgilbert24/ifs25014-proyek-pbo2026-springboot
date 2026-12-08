package org.delcom.proyek.domain.entity;

import java.util.List;

/**
 * Complete NL-BI query execution result ready for UI presentation, explanation inspection, and CSV export.
 */
public record QueryResult(
        int questionId,
        String question,
        QueryPlan plan,
        String planJson,
        String modelName,
        QuestionStatus status,
        long durationMs,
        Double scalarValue,
        long transactionCount,
        PeriodComparison comparison,
        List<GroupedDataPoint> groupedPoints,
        List<Transaction> topTransactions,
        String answerSummary,
        String explanationText
) {

    public QueryResult {
        groupedPoints = groupedPoints == null ? List.of() : List.copyOf(groupedPoints);
        topTransactions = topTransactions == null ? List.of() : List.copyOf(topTransactions);
    }
}
