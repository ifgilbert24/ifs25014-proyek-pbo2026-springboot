package org.delcom.proyek.domain.entity;

/**
 * Allowed structured filters for NL-BI queries.
 *
 * @param type     optional transaction type filter
 * @param category optional category filter
 */
public record QueryFilters(TransactionType type, String category) {

    public static final QueryFilters NONE = new QueryFilters(null, null);

    public QueryFilters {
        category = (category == null || category.isBlank()) ? null : category.trim();
    }
}
