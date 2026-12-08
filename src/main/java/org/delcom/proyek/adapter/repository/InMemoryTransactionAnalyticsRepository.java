package org.delcom.proyek.adapter.repository;

import org.delcom.proyek.domain.entity.AggregateMetricResult;
import org.delcom.proyek.domain.entity.DatePeriod;
import org.delcom.proyek.domain.entity.GroupBy;
import org.delcom.proyek.domain.entity.GroupedDataPoint;
import org.delcom.proyek.domain.entity.QueryFilters;
import org.delcom.proyek.domain.entity.QueryMetric;
import org.delcom.proyek.domain.entity.Transaction;
import org.delcom.proyek.domain.repository.ITransactionAnalyticsRepository;
import org.delcom.proyek.domain.repository.ITransactionRepository;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * In-memory implementation of {@link ITransactionAnalyticsRepository} backed by {@link ITransactionRepository}.
 */
public class InMemoryTransactionAnalyticsRepository implements ITransactionAnalyticsRepository {

    private final ITransactionRepository transactionRepository;

    public InMemoryTransactionAnalyticsRepository(ITransactionRepository transactionRepository) {
        this.transactionRepository = Objects.requireNonNull(
                transactionRepository,
                "transactionRepository tidak boleh null"
        );
    }

    @Override
    public AggregateMetricResult aggregateScalar(
            int userId,
            QueryMetric metric,
            QueryFilters filters,
            DatePeriod period
    ) {
        List<Transaction> matching = filterTransactions(userId, filters, period);
        return new AggregateMetricResult(computeMetric(matching, metric), matching.size());
    }

    @Override
    public List<GroupedDataPoint> aggregateGrouped(
            int userId,
            QueryMetric metric,
            QueryFilters filters,
            DatePeriod period,
            GroupBy groupBy
    ) {
        if (groupBy == null || groupBy == GroupBy.NONE) {
            throw new IllegalArgumentException("GroupBy tidak boleh NONE untuk agregasi berkelompok.");
        }
        List<Transaction> matching = filterTransactions(userId, filters, period);
        Map<String, List<Transaction>> grouped = matching.stream()
                .collect(Collectors.groupingBy(tx -> groupKey(tx, groupBy)));

        Comparator<GroupedDataPoint> comparator = (groupBy == GroupBy.DAY || groupBy == GroupBy.MONTH)
                ? Comparator.comparing(GroupedDataPoint::label)
                : Comparator.comparingDouble(GroupedDataPoint::value).reversed()
                        .thenComparing(GroupedDataPoint::label);

        return grouped.entrySet().stream()
                .map(entry -> new GroupedDataPoint(
                        entry.getKey(),
                        computeMetric(entry.getValue(), metric),
                        entry.getValue().size()
                ))
                .sorted(comparator)
                .toList();
    }

    @Override
    public List<Transaction> findTopTransactions(
            int userId,
            QueryFilters filters,
            DatePeriod period,
            int limit
    ) {
        return filterTransactions(userId, filters, period).stream()
                .sorted(Comparator.comparingLong(Transaction::getAmount).reversed()
                        .thenComparing(Transaction::getCreatedAt, Comparator.reverseOrder())
                        .thenComparing(Transaction::getId, Comparator.reverseOrder()))
                .limit(limit)
                .toList();
    }

    @Override
    public List<String> findDistinctCategories(int userId) {
        return transactionRepository.findByUserId(userId).stream()
                .map(Transaction::getCategory)
                .distinct()
                .sorted()
                .toList();
    }

    private List<Transaction> filterTransactions(int userId, QueryFilters filters, DatePeriod period) {
        QueryFilters effective = filters == null ? QueryFilters.NONE : filters;
        return transactionRepository.findByUserId(userId).stream()
                .filter(tx -> {
                    LocalDate date = tx.getCreatedAt().toLocalDate();
                    return !date.isBefore(period.from()) && !date.isAfter(period.to());
                })
                .filter(tx -> effective.type() == null || tx.getType() == effective.type())
                .filter(tx -> effective.category() == null
                        || tx.getCategory().equalsIgnoreCase(effective.category()))
                .toList();
    }

    private static String groupKey(Transaction tx, GroupBy groupBy) {
        if (groupBy == GroupBy.CATEGORY) {
            return tx.getCategory();
        }
        if (groupBy == GroupBy.TYPE) {
            return tx.getType().label();
        }
        if (groupBy == GroupBy.DAY) {
            return tx.getCreatedAt().toLocalDate().toString();
        }
        return String.format("%04d-%02d", tx.getCreatedAt().getYear(), tx.getCreatedAt().getMonthValue());
    }

    private static double computeMetric(List<Transaction> txs, QueryMetric metric) {
        if (txs.isEmpty()) {
            return 0.0;
        }
        return switch (metric) {
            case SUM -> (double) txs.stream().mapToLong(Transaction::getAmount).sum();
            case AVG -> txs.stream().mapToLong(Transaction::getAmount).average().orElse(0.0);
            case COUNT -> (double) txs.size();
            case MIN -> (double) txs.stream().mapToLong(Transaction::getAmount).min().orElse(0L);
            case MAX -> (double) txs.stream().mapToLong(Transaction::getAmount).max().orElse(0L);
        };
    }
}
