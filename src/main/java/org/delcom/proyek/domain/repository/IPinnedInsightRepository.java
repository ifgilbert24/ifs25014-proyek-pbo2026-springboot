package org.delcom.proyek.domain.repository;

import org.delcom.proyek.domain.entity.PinnedInsight;

import java.util.List;

/**
 * Port for persisting and querying user-owned pinned dashboard insights.
 */
public interface IPinnedInsightRepository {

    PinnedInsight save(PinnedInsight insight);

    List<PinnedInsight> findByUserId(int userId);

    boolean deleteByIdAndUserId(int id, int userId);
}
