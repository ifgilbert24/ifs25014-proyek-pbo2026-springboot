package org.delcom.proyek.domain.repository;

import org.delcom.proyek.domain.entity.AggregateMetricResult;
import org.delcom.proyek.domain.entity.DatePeriod;
import org.delcom.proyek.domain.entity.GroupBy;
import org.delcom.proyek.domain.entity.GroupedDataPoint;
import org.delcom.proyek.domain.entity.QueryFilters;
import org.delcom.proyek.domain.entity.QueryMetric;
import org.delcom.proyek.domain.entity.Transaction;

import java.util.List;

/**
 * Port for executing user-scoped analytical aggregations and rankings in the persistence store.
 */
public interface ITransactionAnalyticsRepository {

    AggregateMetricResult aggregateScalar(int userId, QueryMetric metric, QueryFilters filters, DatePeriod period);

    List<GroupedDataPoint> aggregateGrouped(
            int userId,
            QueryMetric metric,
            QueryFilters filters,
            DatePeriod period,
            GroupBy groupBy
    );

    List<Transaction> findTopTransactions(int userId, QueryFilters filters, DatePeriod period, int limit);

    List<String> findDistinctCategories(int userId);
}
