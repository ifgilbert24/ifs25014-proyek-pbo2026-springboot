package org.delcom.proyek.domain.entity;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * Domain entity representing a personal cashflow transaction.
 */
public class Transaction {

    private final int id;
    private final int userId;
    private String description;
    private long amount;
    private TransactionType type;
    private String category;
    private String proofPath;
    private final LocalDateTime createdAt;

    public Transaction(
            int id,
            int userId,
            String description,
            long amount,
            TransactionType type,
            String proofPath,
            LocalDateTime createdAt
    ) {
        this(id, userId, description, amount, type, TransactionCategories.DEFAULT_CATEGORY, proofPath, createdAt);
    }

    public Transaction(
            int id,
            int userId,
            String description,
            long amount,
            TransactionType type,
            String category,
            String proofPath,
            LocalDateTime createdAt
    ) {
        this.id = id;
        this.userId = userId;
        this.description = description;
        this.amount = amount;
        this.type = type == null ? TransactionType.EXPENSE : type;
        this.category = TransactionCategories.normalize(category);
        this.proofPath = proofPath;
        this.createdAt = createdAt == null ? LocalDateTime.now() : createdAt;
    }

    public int getId() {
        return id;
    }

    public int getUserId() {
        return userId;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public long getAmount() {
        return amount;
    }

    public void setAmount(long amount) {
        this.amount = amount;
    }

    public TransactionType getType() {
        return type;
    }

    public void setType(TransactionType type) {
        this.type = type == null ? TransactionType.EXPENSE : type;
    }

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = TransactionCategories.normalize(category);
    }

    public String getProofPath() {
        return proofPath;
    }

    public void setProofPath(String proofPath) {
        this.proofPath = proofPath;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    /**
     * Returns positive amount for {@link TransactionType#INCOME} and negative for {@link TransactionType#EXPENSE}.
     *
     * @return signed amount contribution to balance
     */
    public long signedAmount() {
        return type == TransactionType.INCOME ? amount : -amount;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Transaction other)) {
            return false;
        }
        return id == other.id;
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }

    @Override
    public String toString() {
        return "Transaction{id=" + id + ", userId=" + userId + ", description='" + description
                + "', amount=" + amount + ", type=" + type + ", category='" + category + "'}";
    }
}
