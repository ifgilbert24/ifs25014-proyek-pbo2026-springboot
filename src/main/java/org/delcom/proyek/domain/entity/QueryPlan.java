package org.delcom.proyek.domain.entity;

import java.util.List;

/**
 * Structured, validated query plan generated from a natural-language question.
 */
public record QueryPlan(
        QueryIntent intent,
        QueryMetric metric,
        QueryFilters filters,
        List<DatePeriod> periods,
        GroupBy groupBy,
        Integer limit,
        ChartType chart,
        String clarificationMessage,
        List<String> suggestedInterpretations
) {

    public QueryPlan {
        filters = filters == null ? QueryFilters.NONE : filters;
        periods = periods == null ? List.of() : List.copyOf(periods);
        groupBy = groupBy == null ? GroupBy.NONE : groupBy;
        chart = chart == null ? ChartType.NUMBER : chart;
        clarificationMessage = (clarificationMessage == null || clarificationMessage.isBlank())
                ? null
                : clarificationMessage.trim();
        suggestedInterpretations = suggestedInterpretations == null ? List.of() : List.copyOf(suggestedInterpretations);
    }
}
