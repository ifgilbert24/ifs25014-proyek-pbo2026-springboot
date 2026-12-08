package org.delcom.proyek.usecase;

import org.delcom.proyek.domain.entity.SortOption;
import org.delcom.proyek.domain.entity.Transaction;
import org.delcom.proyek.domain.entity.TransactionCategories;
import org.delcom.proyek.domain.entity.TransactionType;
import org.delcom.proyek.domain.entity.TransactionTypeFilter;
import org.delcom.proyek.domain.exception.EntityNotFoundException;
import org.delcom.proyek.domain.exception.ValidationException;
import org.delcom.proyek.domain.repository.ITransactionRepository;

import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Use cases for personal cashflow transactions, balance calculations, filtering, and sorting.
 */
public class FinanceUseCase {

    private final ITransactionRepository transactionRepository;

    public FinanceUseCase(ITransactionRepository transactionRepository) {
        this.transactionRepository = Objects.requireNonNull(
                transactionRepository,
                "transactionRepository tidak boleh null"
        );
    }

    public Transaction addTransaction(
            int userId,
            String description,
            long amount,
            TransactionType type,
            String proofPath
    ) throws ValidationException {
        return addTransaction(
                userId,
                description,
                amount,
                type,
                TransactionCategories.DEFAULT_CATEGORY,
                proofPath
        );
    }

    public Transaction addTransaction(
            int userId,
            String description,
            long amount,
            TransactionType type,
            String category,
            String proofPath
    ) throws ValidationException {
        validateUserId(userId);
        String validDescription = validateDescription(description);
        validateAmount(amount);
        TransactionType validType = validateType(type);
        String normalizedCategory = TransactionCategories.normalize(category);
        String normalizedProof = normalizeProofPath(proofPath);
        return transactionRepository.create(
                userId,
                validDescription,
                amount,
                validType,
                normalizedCategory,
                normalizedProof
        );
    }

    public Transaction addTransaction(
            int userId,
            String description,
            String amountText,
            TransactionType type,
            String proofPath
    ) throws ValidationException {
        long parsedAmount = parseAmountText(amountText);
        return addTransaction(userId, description, parsedAmount, type, proofPath);
    }

    public Transaction updateTransaction(
            int userId,
            int transactionId,
            String description,
            long amount,
            TransactionType type,
            String proofPath
    ) throws ValidationException, EntityNotFoundException {
        Transaction existing = requireOwnedTransaction(userId, transactionId);
        return updateTransaction(
                userId,
                transactionId,
                description,
                amount,
                type,
                existing.getCategory(),
                proofPath
        );
    }

    public Transaction updateTransaction(
            int userId,
            int transactionId,
            String description,
            long amount,
            TransactionType type,
            String category,
            String proofPath
    ) throws ValidationException, EntityNotFoundException {
        Transaction existing = requireOwnedTransaction(userId, transactionId);
        existing.setDescription(validateDescription(description));
        validateAmount(amount);
        existing.setAmount(amount);
        existing.setType(validateType(type));
        existing.setCategory(category);
        if (proofPath != null) {
            existing.setProofPath(normalizeProofPath(proofPath));
        }
        return transactionRepository.update(existing);
    }

    public void deleteTransaction(int userId, int transactionId)
            throws ValidationException, EntityNotFoundException {
        requireOwnedTransaction(userId, transactionId);
        transactionRepository.deleteById(transactionId);
    }

    public Transaction getTransaction(int userId, int transactionId)
            throws ValidationException, EntityNotFoundException {
        return requireOwnedTransaction(userId, transactionId);
    }

    public List<Transaction> listTransactions(
            int userId,
            String keyword,
            TransactionTypeFilter typeFilter,
            SortOption sortOption
    ) throws ValidationException {
        return listTransactions(userId, keyword, typeFilter, null, sortOption);
    }

    public List<Transaction> listTransactions(
            int userId,
            String keyword,
            TransactionTypeFilter typeFilter,
            String categoryFilter,
            SortOption sortOption
    ) throws ValidationException {
        validateUserId(userId);
        String normalizedKeyword = keyword == null ? "" : keyword.trim().toLowerCase(Locale.ROOT);
        TransactionTypeFilter effectiveFilter = typeFilter == null ? TransactionTypeFilter.ALL : typeFilter;
        String normalizedCategory = categoryFilter == null ? "" : categoryFilter.trim();
        SortOption effectiveSort = sortOption == null ? SortOption.NEWEST_FIRST : sortOption;

        return transactionRepository.findByUserId(userId).stream()
                .filter(effectiveFilter::matches)
                .filter(tx -> normalizedCategory.isEmpty()
                        || tx.getCategory().equalsIgnoreCase(normalizedCategory))
                .filter(tx -> normalizedKeyword.isEmpty()
                        || tx.getDescription().toLowerCase(Locale.ROOT).contains(normalizedKeyword))
                .sorted(effectiveSort.comparator())
                .toList();
    }

    public List<Transaction> listTransactions(int userId) throws ValidationException {
        return listTransactions(userId, null, TransactionTypeFilter.ALL, null, SortOption.NEWEST_FIRST);
    }

    public long getTotalIncome(int userId) throws ValidationException {
        validateUserId(userId);
        return transactionRepository.findByUserId(userId).stream()
                .filter(tx -> tx.getType() == TransactionType.INCOME)
                .mapToLong(Transaction::getAmount)
                .sum();
    }

    public long getTotalExpense(int userId) throws ValidationException {
        validateUserId(userId);
        return transactionRepository.findByUserId(userId).stream()
                .filter(tx -> tx.getType() == TransactionType.EXPENSE)
                .mapToLong(Transaction::getAmount)
                .sum();
    }

    public long getBalance(int userId) throws ValidationException {
        validateUserId(userId);
        return transactionRepository.findByUserId(userId).stream()
                .mapToLong(Transaction::signedAmount)
                .sum();
    }

    public int countTransactions(int userId) throws ValidationException {
        validateUserId(userId);
        return transactionRepository.findByUserId(userId).size();
    }

    public static long parseAmountText(String amountText) throws ValidationException {
        String trimmed = amountText == null ? "" : amountText.trim();
        if (trimmed.isEmpty()) {
            throw new ValidationException("Jumlah transaksi wajib diisi.");
        }
        try {
            long parsed = Long.parseLong(trimmed);
            validateAmount(parsed);
            return parsed;
        } catch (NumberFormatException ex) {
            throw new ValidationException("Jumlah transaksi harus berupa angka bulat yang valid.");
        }
    }

    private Transaction requireOwnedTransaction(int userId, int transactionId)
            throws ValidationException, EntityNotFoundException {
        validateUserId(userId);
        if (transactionId <= 0) {
            throw new ValidationException("ID transaksi tidak valid.");
        }
        Transaction tx = transactionRepository.findById(transactionId)
                .orElseThrow(() -> new EntityNotFoundException(
                        "Transaksi dengan ID " + transactionId + " tidak ditemukan."
                ));
        if (tx.getUserId() != userId) {
            throw new ValidationException("Anda tidak memiliki akses ke transaksi ini.");
        }
        return tx;
    }

    private static void validateUserId(int userId) throws ValidationException {
        if (userId <= 0) {
            throw new ValidationException("ID pengguna tidak valid.");
        }
    }

    private static String validateDescription(String description) throws ValidationException {
        String trimmed = description == null ? "" : description.trim();
        if (trimmed.isEmpty()) {
            throw new ValidationException("Keterangan transaksi wajib diisi.");
        }
        return trimmed;
    }

    private static void validateAmount(long amount) throws ValidationException {
        if (amount <= 0) {
            throw new ValidationException("Jumlah transaksi harus lebih dari 0.");
        }
    }

    private static TransactionType validateType(TransactionType type) throws ValidationException {
        if (type == null) {
            throw new ValidationException("Tipe transaksi wajib dipilih.");
        }
        return type;
    }

    private static String normalizeProofPath(String proofPath) {
        if (proofPath == null || proofPath.isBlank()) {
            return null;
        }
        return proofPath.trim();
    }
}
