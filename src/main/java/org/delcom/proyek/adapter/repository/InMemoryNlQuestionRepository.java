package org.delcom.proyek.adapter.repository;

import org.delcom.proyek.domain.entity.NlBiAdminStats;
import org.delcom.proyek.domain.entity.NlQuestionRecord;
import org.delcom.proyek.domain.repository.INlQuestionRepository;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * In-memory implementation of {@link INlQuestionRepository} for unit tests.
 */
public class InMemoryNlQuestionRepository extends InMemoryRepository<NlQuestionRecord> implements INlQuestionRepository {

    @Override
    protected int getId(NlQuestionRecord entity) {
        return entity.id();
    }

    @Override
    public synchronized NlQuestionRecord save(NlQuestionRecord record) {
        int id = record.id() > 0 ? record.id() : nextId();
        LocalDateTime createdAt = record.createdAt() == null ? LocalDateTime.now() : record.createdAt();
        NlQuestionRecord persisted = new NlQuestionRecord(
                id,
                record.userId(),
                record.question(),
                record.planJson(),
                record.status(),
                record.durationMs(),
                record.model(),
                record.rating(),
                record.feedbackComment(),
                createdAt
        );
        return super.save(persisted);
    }

    @Override
    public synchronized Optional<NlQuestionRecord> findById(int id) {
        return super.findById(id);
    }

    @Override
    public synchronized List<NlQuestionRecord> findByUserId(int userId, int limit) {
        return findBy(r -> r.userId() == userId).stream()
                .sorted(Comparator.comparing(NlQuestionRecord::createdAt).reversed()
                        .thenComparing(NlQuestionRecord::id, Comparator.reverseOrder()))
                .limit(limit)
                .toList();
    }

    @Override
    public synchronized boolean updateRating(int id, int userId, int rating, String feedbackComment) {
        Optional<NlQuestionRecord> existing = findById(id);
        if (existing.isEmpty() || existing.get().userId() != userId) {
            return false;
        }
        NlQuestionRecord current = existing.get();
        super.save(new NlQuestionRecord(
                current.id(),
                current.userId(),
                current.question(),
                current.planJson(),
                current.status(),
                current.durationMs(),
                current.model(),
                rating,
                feedbackComment,
                current.createdAt()
        ));
        return true;
    }

    @Override
    public synchronized boolean deleteByIdAndUserId(int id, int userId) {
        Optional<NlQuestionRecord> existing = findById(id);
        if (existing.isEmpty() || existing.get().userId() != userId) {
            return false;
        }
        return deleteById(id);
    }

    @Override
    public synchronized NlBiAdminStats computeAdminStats() {
        List<NlBiAdminStatsCalculator.Sample> samples = findAll().stream()
                .map(r -> new NlBiAdminStatsCalculator.Sample(r.status(), r.durationMs(), r.model(), r.rating()))
                .toList();
        return NlBiAdminStatsCalculator.compute(samples);
    }
}
