package org.delcom.proyek.domain.entity;

/**
 * Filter options for cashflow transaction listings.
 */
public enum TransactionTypeFilter {
    ALL("Semua Tipe"),
    INCOME("Pemasukan"),
    EXPENSE("Pengeluaran");

    private final String label;

    TransactionTypeFilter(String label) {
        this.label = label;
    }

    /**
     * Display label for UI controls.
     *
     * @return filter label
     */
    public String label() {
        return label;
    }

    /**
     * Evaluates whether the given transaction satisfies this filter.
     *
     * @param transaction transaction to check
     * @return {@code true} if the transaction matches
     */
    public boolean matches(Transaction transaction) {
        if (transaction == null) {
            return false;
        }
        return switch (this) {
            case ALL -> true;
            case INCOME -> transaction.getType() == TransactionType.INCOME;
            case EXPENSE -> transaction.getType() == TransactionType.EXPENSE;
        };
    }
}
