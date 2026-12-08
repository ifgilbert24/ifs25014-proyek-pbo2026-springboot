package org.delcom.proyek.domain.repository;

import org.delcom.proyek.domain.entity.Transaction;
import org.delcom.proyek.domain.entity.TransactionCategories;
import org.delcom.proyek.domain.entity.TransactionType;

import java.util.List;

/**
 * Repository port for managing {@link Transaction} records.
 */
public interface ITransactionRepository extends IRepository<Transaction, Integer> {

    Transaction create(
            int userId,
            String description,
            long amount,
            TransactionType type,
            String category,
            String proofPath
    );

    default Transaction create(int userId, String description, long amount, TransactionType type, String proofPath) {
        return create(userId, description, amount, type, TransactionCategories.DEFAULT_CATEGORY, proofPath);
    }

    List<Transaction> findByUserId(int userId);

    Transaction update(Transaction transaction);
}
