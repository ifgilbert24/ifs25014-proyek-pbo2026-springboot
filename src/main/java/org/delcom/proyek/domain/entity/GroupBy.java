package org.delcom.proyek.domain.entity;

import java.util.Locale;

/**
 * Grouping dimensions allowed in NL-BI query plans.
 */
public enum GroupBy {
    NONE("none", "Tanpa Pengelompokan"),
    CATEGORY("category", "Kategori"),
    DAY("day", "Hari"),
    MONTH("month", "Bulan"),
    TYPE("type", "Tipe");

    private final String wireValue;
    private final String label;

    GroupBy(String wireValue, String label) {
        this.wireValue = wireValue;
        this.label = label;
    }

    public String wireValue() {
        return wireValue;
    }

    public String label() {
        return label;
    }

    public static GroupBy fromWire(String raw) {
        if (raw == null || raw.isBlank()) {
            return NONE;
        }
        String normalized = raw.trim().toLowerCase(Locale.ROOT);
        for (GroupBy value : values()) {
            if (value.wireValue.equals(normalized)) {
                return value;
            }
        }
        throw new IllegalArgumentException("Dimensi group_by tidak dikenali: " + raw);
    }
}
