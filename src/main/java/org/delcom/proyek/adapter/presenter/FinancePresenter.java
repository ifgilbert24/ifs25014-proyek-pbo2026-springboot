package org.delcom.proyek.adapter.presenter;

import org.delcom.proyek.domain.entity.Transaction;
import org.delcom.proyek.domain.entity.TransactionType;
import org.delcom.proyek.domain.entity.User;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Formats domain entities and monetary amounts for notifications, summary cards, and UI grids.
 */
public class FinancePresenter {

    private static final DateTimeFormatter DATE_TIME_FORMATTER =
            DateTimeFormatter.ofPattern("dd MMM yyyy HH:mm", Locale.forLanguageTag("id-ID"));

    private final DecimalFormat currencyFormatter;

    public FinancePresenter() {
        DecimalFormatSymbols symbols = DecimalFormatSymbols.getInstance(Locale.US);
        symbols.setGroupingSeparator(',');
        symbols.setDecimalSeparator('.');
        this.currencyFormatter = new DecimalFormat("#,##0.00", symbols);
    }

    /**
     * Formats an amount using comma thousands separators and two decimals, e.g. {@code Rp 1,000,000.00}.
     *
     * @param amount amount in Rupiah
     * @return formatted Rupiah string
     */
    public String formatCurrency(long amount) {
        return "Rp " + currencyFormatter.format(amount);
    }

    /**
     * Formats a net balance string, e.g. {@code Saldo: Rp 4,975,000.00}.
     *
     * @param balance net cashflow balance
     * @return formatted balance label
     */
    public String formatBalance(long balance) {
        return "Saldo: " + formatCurrency(balance);
    }

    /**
     * Returns localized display label for a transaction type.
     *
     * @param type transaction type
     * @return {@code "Pemasukan"} or {@code "Pengeluaran"}
     */
    public String formatType(TransactionType type) {
        return type.label();
    }

    /**
     * Formats a single transaction summary line matching module reference:
     * {@code [<id>] <keterangan> | Rp 1,000,000.00 | [<Pemasukan/Pengeluaran>]}.
     *
     * @param tx transaction entity
     * @return formatted transaction line
     */
    public String formatTransactionLine(Transaction tx) {
        return "[" + tx.getId() + "] "
                + tx.getDescription()
                + " | " + formatCurrency(tx.getAmount())
                + " | [" + formatType(tx.getType()) + "]";
    }

    /**
     * Formats timestamp for transaction grids.
     *
     * @param createdAt timestamp
     * @return formatted date-time string
     */
    public String formatDateTime(LocalDateTime createdAt) {
        return DATE_TIME_FORMATTER.format(createdAt);
    }

    /**
     * Formats user summary label for admin inspection selectors.
     *
     * @param user user entity
     * @return summary text
     */
    public String formatUserSummary(User user) {
        return user.getFullName() + " (@" + user.getUsername() + ") [" + user.getRole().name() + "]";
    }
}
