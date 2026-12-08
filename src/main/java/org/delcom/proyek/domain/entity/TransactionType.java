package org.delcom.proyek.domain.entity;

/**
 * Categorizes cashflow transactions as income or expense.
 */
public enum TransactionType {
    INCOME("Pemasukan"),
    EXPENSE("Pengeluaran");

    private final String label;

    TransactionType(String label) {
        this.label = label;
    }

    /**
     * Human-readable Indonesian label for the transaction type.
     *
     * @return display label
     */
    public String label() {
        return label;
    }
}
