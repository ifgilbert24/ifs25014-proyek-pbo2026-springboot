package org.delcom.proyek.adapter.repository;

import org.delcom.proyek.domain.entity.SortOption;
import org.delcom.proyek.domain.entity.Transaction;
import org.delcom.proyek.domain.entity.TransactionType;
import org.delcom.proyek.domain.repository.ITransactionRepository;

import java.time.LocalDateTime;
import java.util.List;

/**
 * In-memory {@link ITransactionRepository} adapter for fast unit testing.
 */
public class TransactionRepository extends InMemoryRepository<Transaction> implements ITransactionRepository {

    @Override
    protected int getId(Transaction entity) {
        return entity.getId();
    }

    @Override
    public synchronized Transaction create(
            int userId,
            String description,
            long amount,
            TransactionType type,
            String category,
            String proofPath
    ) {
        Transaction tx = new Transaction(
                nextId(),
                userId,
                description,
                amount,
                type,
                category,
                proofPath,
                LocalDateTime.now()
        );
        return save(tx);
    }

    @Override
    public synchronized List<Transaction> findByUserId(int userId) {
        return findBy(tx -> tx.getUserId() == userId).stream()
                .sorted(SortOption.NEWEST_FIRST.comparator())
                .toList();
    }

    @Override
    public synchronized Transaction save(Transaction entity) {
        if (entity.getId() <= 0) {
            Transaction persisted = new Transaction(
                    nextId(),
                    entity.getUserId(),
                    entity.getDescription(),
                    entity.getAmount(),
                    entity.getType(),
                    entity.getCategory(),
                    entity.getProofPath(),
                    entity.getCreatedAt()
            );
            return super.save(persisted);
        }
        return super.save(entity);
    }

    @Override
    public synchronized Transaction update(Transaction transaction) {
        return super.save(transaction);
    }
}
