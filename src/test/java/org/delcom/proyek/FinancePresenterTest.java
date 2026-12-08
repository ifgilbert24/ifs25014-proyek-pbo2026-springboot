package org.delcom.proyek;

import org.delcom.proyek.adapter.presenter.FinancePresenter;
import org.delcom.proyek.domain.entity.Role;
import org.delcom.proyek.domain.entity.Transaction;
import org.delcom.proyek.domain.entity.TransactionType;
import org.delcom.proyek.domain.entity.User;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class FinancePresenterTest {

    @Test
    void formatsCurrencyBalanceLinesDatesAndUsers() {
        FinancePresenter presenter = new FinancePresenter();

        assertEquals("Rp 1,000,000.00", presenter.formatCurrency(1_000_000L));
        assertEquals("Saldo: Rp 4,975,000.00", presenter.formatBalance(4_975_000L));
        assertEquals("Pemasukan", presenter.formatType(TransactionType.INCOME));
        assertEquals("Pengeluaran", presenter.formatType(TransactionType.EXPENSE));

        Transaction tx = new Transaction(
                7,
                1,
                "Gaji Bulanan",
                1_000_000L,
                TransactionType.INCOME,
                null,
                LocalDateTime.of(2026, 5, 10, 14, 30)
        );
        assertEquals("[7] Gaji Bulanan | Rp 1,000,000.00 | [Pemasukan]", presenter.formatTransactionLine(tx));
        assertFalse(presenter.formatDateTime(tx.getCreatedAt()).isBlank());

        User user = new User(1, "admin", "h", "Administrator", Role.ADMIN, null);
        assertEquals("Administrator (@admin) [ADMIN]", presenter.formatUserSummary(user));
    }
}
