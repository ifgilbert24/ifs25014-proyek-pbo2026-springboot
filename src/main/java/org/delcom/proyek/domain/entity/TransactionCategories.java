package org.delcom.proyek.domain.entity;

import java.util.List;

/**
 * Default transaction categories and normalization utilities.
 */
public final class TransactionCategories {

    public static final String DEFAULT_CATEGORY = "Tanpa kategori";

    public static final List<String> DEFAULTS = List.of(
            DEFAULT_CATEGORY,
            "Makanan",
            "Transport",
            "Tagihan",
            "Belanja",
            "Kesehatan",
            "Hiburan",
            "Pendidikan",
            "Gaji",
            "Bisnis",
            "Lainnya"
    );

    private TransactionCategories() {
    }

    /**
     * Normalizes a transaction category, falling back to {@link #DEFAULT_CATEGORY} when blank.
     *
     * @param category raw category name
     * @return normalized non-empty category name up to 100 characters
     */
    public static String normalize(String category) {
        if (category == null || category.isBlank()) {
            return DEFAULT_CATEGORY;
        }
        String trimmed = category.trim();
        return trimmed.length() > 100 ? trimmed.substring(0, 100) : trimmed;
    }
}
