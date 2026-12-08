package org.delcom.proyek.adapter.repository;

import org.delcom.proyek.domain.entity.NlBiAdminStats;
import org.delcom.proyek.domain.entity.QuestionStatus;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Shared calculator for aggregate NL-BI administrator statistics without exposing user questions or transactions.
 */
final class NlBiAdminStatsCalculator {

    record Sample(QuestionStatus status, long durationMs, String model, Integer rating) {
    }

    private NlBiAdminStatsCalculator() {
    }

    static NlBiAdminStats compute(List<Sample> samples) {
        if (samples.isEmpty()) {
            return new NlBiAdminStats(0, 0, 0, 0, 0, 0, 0.0, 0.0, 0, 0, 0, 0.0, Map.of());
        }

        EnumMap<QuestionStatus, Long> statusCounts = new EnumMap<>(QuestionStatus.class);
        long totalDuration = 0;
        long rated = 0;
        long positive = 0;
        List<Long> durations = new ArrayList<>(samples.size());
        Map<String, Long> byModel = new LinkedHashMap<>();

        for (Sample sample : samples) {
            statusCounts.merge(sample.status(), 1L, Long::sum);
            totalDuration += sample.durationMs();
            durations.add(sample.durationMs());
            if (sample.rating() != null) {
                rated++;
                if (sample.rating() > 0) {
                    positive++;
                }
            }
            byModel.merge(sample.model(), 1L, Long::sum);
        }

        Collections.sort(durations);
        int p95Index = (int) Math.ceil(0.95 * durations.size()) - 1;
        long p95 = durations.get(Math.max(0, p95Index));
        long total = samples.size();
        long failed = statusCounts.getOrDefault(QuestionStatus.FAILED, 0L);
        double failureRate = (failed * 100.0) / total;
        double avgDuration = (double) totalDuration / total;
        double positiveRate = rated == 0 ? 0.0 : (positive * 100.0) / rated;

        return new NlBiAdminStats(
                total,
                statusCounts.getOrDefault(QuestionStatus.SUCCESS, 0L),
                statusCounts.getOrDefault(QuestionStatus.EMPTY, 0L),
                statusCounts.getOrDefault(QuestionStatus.CLARIFY, 0L),
                statusCounts.getOrDefault(QuestionStatus.OUT_OF_SCOPE, 0L),
                failed,
                failureRate,
                avgDuration,
                p95,
                rated,
                positive,
                positiveRate,
                byModel
        );
    }
}
