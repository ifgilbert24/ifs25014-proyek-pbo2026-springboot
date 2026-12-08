package org.delcom.proyek.domain.entity;

import java.util.Locale;

/**
 * Presentation format for an NL-BI answer.
 */
public enum ChartType {
    NUMBER("number"),
    TABLE("table"),
    BAR("bar"),
    LINE("line");

    private final String wireValue;

    ChartType(String wireValue) {
        this.wireValue = wireValue;
    }

    public String wireValue() {
        return wireValue;
    }

    public static ChartType fromWire(String raw) {
        if (raw == null || raw.isBlank()) {
            return NUMBER;
        }
        String normalized = raw.trim().toLowerCase(Locale.ROOT);
        for (ChartType value : values()) {
            if (value.wireValue.equals(normalized)) {
                return value;
            }
        }
        throw new IllegalArgumentException("Tipe visualisasi tidak dikenali: " + raw);
    }
}
