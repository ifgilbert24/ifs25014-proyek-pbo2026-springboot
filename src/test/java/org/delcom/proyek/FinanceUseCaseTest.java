package org.delcom.proyek;

import org.delcom.proyek.adapter.repository.TransactionRepository;
import org.delcom.proyek.domain.entity.SortOption;
import org.delcom.proyek.domain.entity.Transaction;
import org.delcom.proyek.domain.entity.TransactionCategories;
import org.delcom.proyek.domain.entity.TransactionType;
import org.delcom.proyek.domain.entity.TransactionTypeFilter;
import org.delcom.proyek.domain.exception.EntityNotFoundException;
import org.delcom.proyek.domain.exception.ValidationException;
import org.delcom.proyek.usecase.FinanceUseCase;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class FinanceUseCaseTest {

    @Test
    void crudBalanceFilteringAndSorting() throws Exception {
        TransactionRepository repo = new TransactionRepository();
        FinanceUseCase finance = new FinanceUseCase(repo);

        Transaction gaji = finance.addTransaction(1, "Gaji Bulan Ini", 5_000_000L, TransactionType.INCOME, "Gaji", "  ");
        Transaction makan = finance.addTransaction(1, "Makan Siang", "25000", TransactionType.EXPENSE, "/uploads/m.png");

        assertNull(gaji.getProofPath());
        assertEquals("Gaji", gaji.getCategory());
        assertEquals(TransactionCategories.DEFAULT_CATEGORY, makan.getCategory());
        assertEquals("/uploads/m.png", makan.getProofPath());
        assertEquals(2, finance.countTransactions(1));
        assertEquals(5_000_000L, finance.getTotalIncome(1));
        assertEquals(25_000L, finance.getTotalExpense(1));
        assertEquals(4_975_000L, finance.getBalance(1));

        Transaction fetched = finance.getTransaction(1, gaji.getId());
        assertEquals("Gaji Bulan Ini", fetched.getDescription());

        Transaction updatedWithCategory = finance.updateTransaction(
                1,
                makan.getId(),
                "Makan Malam",
                30_000L,
                TransactionType.EXPENSE,
                "Makanan",
                null
        );
        assertEquals("/uploads/m.png", updatedWithCategory.getProofPath());
        assertEquals("Makanan", updatedWithCategory.getCategory());

        Transaction updatedClearProof = finance.updateTransaction(
                1,
                makan.getId(),
                "Makan Malam Revisi",
                35_000L,
                TransactionType.EXPENSE,
                "   "
        );
        assertNull(updatedClearProof.getProofPath());
        assertEquals("Makanan", updatedClearProof.getCategory());

        List<Transaction> defaultList = finance.listTransactions(1);
        assertEquals(2, defaultList.size());
        assertEquals(makan.getId(), defaultList.getFirst().getId());

        assertEquals(1, finance.listTransactions(1, "gaji", null, null).size());
        assertEquals(1, finance.listTransactions(1, null, null, "Makanan", null).size());
        assertEquals(2, finance.listTransactions(1, "   ", TransactionTypeFilter.ALL, "  ", SortOption.OLDEST_FIRST).size());
        assertEquals(1, finance.listTransactions(1, null, TransactionTypeFilter.EXPENSE, SortOption.AMOUNT_ASC).size());
        assertEquals(0, finance.listTransactions(1, "tidak-ada", TransactionTypeFilter.ALL, SortOption.NEWEST_FIRST).size());

        finance.deleteTransaction(1, gaji.getId());
        assertEquals(1, finance.countTransactions(1));
        assertEquals(-35_000L, finance.getBalance(1));
    }

    @Test
    void validatesOwnershipAndInputs() throws Exception {
        TransactionRepository repo = new TransactionRepository();
        FinanceUseCase finance = new FinanceUseCase(repo);
        Transaction tx = finance.addTransaction(1, "Modal", 100_000L, TransactionType.INCOME, null);

        assertThrows(ValidationException.class, () -> finance.addTransaction(0, "Test", 100L, TransactionType.INCOME, null));
        assertThrows(ValidationException.class, () -> finance.addTransaction(1, null, 100L, TransactionType.INCOME, null));
        assertThrows(ValidationException.class, () -> finance.addTransaction(1, "  ", 100L, TransactionType.INCOME, null));
        assertThrows(ValidationException.class, () -> finance.addTransaction(1, "Test", 0L, TransactionType.INCOME, null));
        assertThrows(ValidationException.class, () -> finance.addTransaction(1, "Test", 100L, null, null));

        assertThrows(ValidationException.class, () -> finance.addTransaction(1, "Test", (String) null, TransactionType.INCOME, null));
        assertThrows(ValidationException.class, () -> finance.addTransaction(1, "Test", "   ", TransactionType.INCOME, null));
        assertThrows(ValidationException.class, () -> finance.addTransaction(1, "Test", "abc", TransactionType.INCOME, null));
        assertThrows(ValidationException.class, () -> finance.addTransaction(1, "Test", "-5", TransactionType.INCOME, null));

        assertThrows(ValidationException.class, () -> finance.getTransaction(1, 0));
        assertThrows(EntityNotFoundException.class, () -> finance.getTransaction(1, 999));
        assertThrows(ValidationException.class, () -> finance.getTransaction(2, tx.getId()));
    }
}
