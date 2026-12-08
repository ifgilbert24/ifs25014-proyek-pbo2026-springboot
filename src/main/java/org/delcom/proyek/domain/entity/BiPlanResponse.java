package org.delcom.proyek.domain.entity;

/**
 * Planner output pairing the parsed {@link QueryPlan}, canonical JSON, and model identifier.
 */
public record BiPlanResponse(QueryPlan plan, String planJson, String modelName) {
}
