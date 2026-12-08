package org.delcom.proyek.domain.entity;

import java.util.Locale;

/**
 * Supported aggregation metrics for NL-BI queries.
 */
public enum QueryMetric {
    SUM("sum", "Total"),
    AVG("avg", "Rata-rata"),
    COUNT("count", "Jumlah Transaksi"),
    MIN("min", "Minimum"),
    MAX("max", "Maksimum");

    private final String wireValue;
    private final String label;

    QueryMetric(String wireValue, String label) {
        this.wireValue = wireValue;
        this.label = label;
    }

    public String wireValue() {
        return wireValue;
    }

    public String label() {
        return label;
    }

    public static QueryMetric fromWire(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("Metrik kueri tidak boleh kosong.");
        }
        String normalized = raw.trim().toLowerCase(Locale.ROOT);
        for (QueryMetric value : values()) {
            if (value.wireValue.equals(normalized)) {
                return value;
            }
        }
        throw new IllegalArgumentException("Metrik kueri tidak dikenali: " + raw);
    }
}
