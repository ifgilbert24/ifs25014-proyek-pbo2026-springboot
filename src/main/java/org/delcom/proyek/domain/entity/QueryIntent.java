package org.delcom.proyek.domain.entity;

import java.util.Locale;

/**
 * Supported NL-BI analytical query intents.
 */
public enum QueryIntent {
    AGGREGATE("aggregate"),
    COMPARE_PERIODS("compare_periods"),
    TOP_N("top_n"),
    TREND("trend"),
    CLARIFY("clarify"),
    OUT_OF_SCOPE("out_of_scope");

    private final String wireValue;

    QueryIntent(String wireValue) {
        this.wireValue = wireValue;
    }

    public String wireValue() {
        return wireValue;
    }

    public static QueryIntent fromWire(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("Intent kueri tidak boleh kosong.");
        }
        String normalized = raw.trim().toLowerCase(Locale.ROOT);
        for (QueryIntent value : values()) {
            if (value.wireValue.equals(normalized)) {
                return value;
            }
        }
        throw new IllegalArgumentException("Intent kueri tidak dikenali: " + raw);
    }
}
