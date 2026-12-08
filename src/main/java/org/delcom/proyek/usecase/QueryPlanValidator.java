package org.delcom.proyek.usecase;

import org.delcom.proyek.domain.entity.DatePeriod;
import org.delcom.proyek.domain.entity.GroupBy;
import org.delcom.proyek.domain.entity.QueryIntent;
import org.delcom.proyek.domain.entity.QueryPlan;
import org.delcom.proyek.domain.exception.ValidationException;

import java.time.temporal.ChronoUnit;

/**
 * Validates structured {@link QueryPlan} instances against the NL-BI whitelist schema before execution.
 */
public class QueryPlanValidator {

    private static final long MAX_PERIOD_DAYS = 1830L;
    private static final int MAX_TOP_LIMIT = 50;

    /**
     * Validates intent, metric, periods, grouping, and limit constraints.
     *
     * @param plan structured plan to validate
     * @throws ValidationException if any constraint is violated
     */
    public void validate(QueryPlan plan) throws ValidationException {
        if (plan == null) {
            throw new ValidationException("Rencana kueri tidak boleh null.");
        }
        if (plan.intent() == null || plan.metric() == null) {
            throw new ValidationException("Intent dan metrik rencana kueri wajib diisi.");
        }

        QueryIntent intent = plan.intent();
        if (intent == QueryIntent.CLARIFY || intent == QueryIntent.OUT_OF_SCOPE) {
            if (plan.clarificationMessage() == null) {
                throw new ValidationException("Pesan klarifikasi wajib diisi untuk status klarifikasi/di luar cakupan.");
            }
            return;
        }
        if (intent == QueryIntent.COMPARE_PERIODS) {
            if (plan.periods().size() != 2) {
                throw new ValidationException("Kueri perbandingan membutuhkan tepat 2 periode tanggal.");
            }
            validatePeriod(plan.periods().get(0));
            validatePeriod(plan.periods().get(1));
            return;
        }
        if (plan.periods().size() != 1) {
            throw new ValidationException("Kueri membutuhkan tepat 1 periode tanggal.");
        }
        validatePeriod(plan.periods().getFirst());
        if (intent == QueryIntent.TOP_N) {
            if (plan.limit() == null || plan.limit() < 1 || plan.limit() > MAX_TOP_LIMIT) {
                throw new ValidationException("Batas peringkat harus antara 1 sampai 50.");
            }
        } else if (intent == QueryIntent.TREND && plan.groupBy() != GroupBy.DAY && plan.groupBy() != GroupBy.MONTH) {
            throw new ValidationException("Kueri tren harus dikelompokkan berdasarkan hari atau bulan.");
        }
    }

    private static void validatePeriod(DatePeriod period) throws ValidationException {
        if (period.from() == null || period.to() == null) {
            throw new ValidationException("Tanggal awal dan akhir periode wajib diisi.");
        }
        if (period.from().isAfter(period.to())) {
            throw new ValidationException("Tanggal awal periode tidak boleh lebih besar dari tanggal akhir.");
        }
        long days = ChronoUnit.DAYS.between(period.from(), period.to());
        if (days > MAX_PERIOD_DAYS) {
            throw new ValidationException("Rentang tanggal maksimal adalah 5 tahun.");
        }
    }
}
