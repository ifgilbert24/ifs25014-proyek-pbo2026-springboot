package org.delcom.proyek.adapter.ai;

import org.delcom.proyek.domain.entity.AiGeneratedTransaction;
import org.delcom.proyek.domain.entity.TransactionCategories;
import org.delcom.proyek.domain.entity.TransactionType;
import org.delcom.proyek.domain.exception.DomainException;
import org.delcom.proyek.domain.exception.ValidationException;
import org.delcom.proyek.domain.repository.IFinanceAiService;

import java.util.List;
import java.util.Locale;

/**
 * Deterministic in-memory AI stub used for offline unit tests.
 */
public class InMemoryFinanceAiService implements IFinanceAiService {

    @Override
    public List<AiGeneratedTransaction> generateTransactions(String prompt) throws DomainException {
        String trimmed = prompt == null ? "" : prompt.trim();
        if (trimmed.isEmpty()) {
            throw new ValidationException("Prompt AI tidak boleh kosong.");
        }
        String lower = trimmed.toLowerCase(Locale.ROOT);
        if (lower.contains("gaji")) {
            return List.of(
                    new AiGeneratedTransaction("Gaji Bulanan", 5_000_000L, TransactionType.INCOME, "Gaji"),
                    new AiGeneratedTransaction("Belanja Kebutuhan Harian", 250_000L, TransactionType.EXPENSE, "Belanja")
            );
        }
        return List.of(
                new AiGeneratedTransaction(
                        "Catatan: " + trimmed,
                        100_000L,
                        TransactionType.EXPENSE,
                        TransactionCategories.DEFAULT_CATEGORY
                )
        );
    }
}
