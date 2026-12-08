package org.delcom.proyek.domain.entity;

import java.time.LocalDate;

/**
 * Inclusive date period used in structured NL-BI query plans.
 *
 * @param label human-readable period label (e.g. "Bulan ini")
 * @param from  inclusive start date
 * @param to    inclusive end date
 */
public record DatePeriod(String label, LocalDate from, LocalDate to) {
}
