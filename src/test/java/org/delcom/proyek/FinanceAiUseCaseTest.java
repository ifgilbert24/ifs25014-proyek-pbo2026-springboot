package org.delcom.proyek;

import org.delcom.proyek.adapter.ai.InMemoryFinanceAiService;
import org.delcom.proyek.adapter.repository.TransactionRepository;
import org.delcom.proyek.domain.entity.AiGeneratedTransaction;
import org.delcom.proyek.domain.entity.Transaction;
import org.delcom.proyek.domain.exception.ValidationException;
import org.delcom.proyek.usecase.FinanceAiUseCase;
import org.delcom.proyek.usecase.FinanceUseCase;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class FinanceAiUseCaseTest {

    @Test
    void generatesAndSavesTransactions() throws Exception {
        FinanceUseCase financeUseCase = new FinanceUseCase(new TransactionRepository());
        FinanceAiUseCase aiUseCase = new FinanceAiUseCase(new InMemoryFinanceAiService(), financeUseCase);

        assertThrows(ValidationException.class, () -> aiUseCase.generateTransactions(null));
        assertThrows(ValidationException.class, () -> aiUseCase.generateTransactions("   "));

        List<AiGeneratedTransaction> generated = aiUseCase.generateTransactions("Terima gaji bulanan");
        assertEquals(2, generated.size());

        List<Transaction> saved = aiUseCase.saveGeneratedTransactions(1, generated);
        assertEquals(2, saved.size());
        assertEquals(4_750_000L, financeUseCase.getBalance(1));

        assertThrows(ValidationException.class, () -> aiUseCase.saveGeneratedTransactions(1, null));
        assertThrows(ValidationException.class, () -> aiUseCase.saveGeneratedTransactions(1, List.of()));
        assertThrows(ValidationException.class,
                () -> aiUseCase.saveGeneratedTransactions(1, Arrays.asList((AiGeneratedTransaction) null)));
    }
}
