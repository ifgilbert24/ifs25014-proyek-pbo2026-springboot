package org.delcom.proyek;

import org.delcom.proyek.adapter.repository.TransactionRepository;
import org.delcom.proyek.adapter.repository.UserRepository;
import org.delcom.proyek.domain.entity.Role;
import org.delcom.proyek.domain.entity.Transaction;
import org.delcom.proyek.domain.entity.TransactionType;
import org.delcom.proyek.domain.entity.User;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InMemoryRepositoryTest {

    @Test
    void testsUserRepositoryAndBaseCrud() {
        UserRepository repo = new UserRepository();
        assertTrue(repo.findById(null).isEmpty());
        assertTrue(repo.findByUsername(null).isEmpty());
        assertFalse(repo.deleteById(null));
        assertFalse(repo.deleteById(999));

        User alice = repo.create("alice", "hash", "Alice", Role.USER);
        alice.setFullName("Alice Updated");
        repo.update(alice);

        assertEquals(alice.getId(), repo.findById(alice.getId()).orElseThrow().getId());
        assertEquals("Alice Updated", repo.findByUsername(" ALICE ").orElseThrow().getFullName());
        assertTrue(repo.findByUsername("missing").isEmpty());
        assertEquals(1, repo.findAll().size());
        assertEquals(1, repo.findBy(u -> u.getRole() == Role.USER).size());

        assertTrue(repo.deleteById(alice.getId()));
        assertTrue(repo.findAll().isEmpty());
    }

    @Test
    void testsTransactionRepository() {
        TransactionRepository repo = new TransactionRepository();
        Transaction first = repo.create(1, "Modal", 500_000L, TransactionType.INCOME, null);
        Transaction second = repo.create(1, "Beli Kopi", 20_000L, TransactionType.EXPENSE, "/uploads/k.png");
        repo.create(2, "User Lain", 10_000L, TransactionType.EXPENSE, null);

        second.setDescription("Beli Kopi Susu");
        repo.update(second);

        List<Transaction> userOne = repo.findByUserId(1);
        assertEquals(2, userOne.size());
        assertEquals(second.getId(), userOne.getFirst().getId());
        assertEquals(first.getId(), userOne.getLast().getId());
        assertEquals(3, repo.findAll().size());
    }
}
