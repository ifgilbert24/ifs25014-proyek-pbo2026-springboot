package org.delcom.proyek.usecase;

import org.delcom.proyek.domain.entity.AiGeneratedTransaction;
import org.delcom.proyek.domain.entity.Transaction;
import org.delcom.proyek.domain.exception.DomainException;
import org.delcom.proyek.domain.exception.ValidationException;
import org.delcom.proyek.domain.repository.IFinanceAiService;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Use cases for generating cashflow transactions using AI and persisting approved suggestions.
 */
public class FinanceAiUseCase {

    private final IFinanceAiService financeAiService;
    private final FinanceUseCase financeUseCase;

    public FinanceAiUseCase(IFinanceAiService financeAiService, FinanceUseCase financeUseCase) {
        this.financeAiService = Objects.requireNonNull(financeAiService, "financeAiService tidak boleh null");
        this.financeUseCase = Objects.requireNonNull(financeUseCase, "financeUseCase tidak boleh null");
    }

    public List<AiGeneratedTransaction> generateTransactions(String prompt) throws DomainException {
        String trimmed = prompt == null ? "" : prompt.trim();
        if (trimmed.isEmpty()) {
            throw new ValidationException("Prompt catatan keuangan wajib diisi.");
        }
        return financeAiService.generateTransactions(trimmed);
    }

    public List<Transaction> saveGeneratedTransactions(int userId, List<AiGeneratedTransaction> items)
            throws ValidationException {
        if (items == null || items.isEmpty()) {
            throw new ValidationException("Tidak ada transaksi hasil AI untuk disimpan.");
        }
        List<Transaction> saved = new ArrayList<>(items.size());
        for (AiGeneratedTransaction item : items) {
            if (item == null) {
                throw new ValidationException("Item transaksi AI tidak boleh null.");
            }
            saved.add(financeUseCase.addTransaction(
                    userId,
                    item.description(),
                    item.amount(),
                    item.type(),
                    item.category(),
                    null
            ));
        }
        return saved;
    }
}
