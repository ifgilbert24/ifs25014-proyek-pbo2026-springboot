package org.delcom.proyek;

import org.delcom.proyek.adapter.repository.JdbcTransactionRepository;
import org.delcom.proyek.adapter.repository.JdbcUserRepository;
import org.delcom.proyek.adapter.repository.SchemaInitializer;
import org.delcom.proyek.domain.entity.Role;
import org.delcom.proyek.domain.entity.Transaction;
import org.delcom.proyek.domain.entity.TransactionType;
import org.delcom.proyek.domain.entity.User;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.Test;

import javax.sql.DataSource;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class JdbcRepositoryTest {

    private DataSource createFreshH2DataSource(String dbName) {
        JdbcDataSource ds = new JdbcDataSource();
        ds.setURL("jdbc:h2:mem:" + dbName + ";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1");
        ds.setUser("sa");
        ds.setPassword("");
        SchemaInitializer.initialize(ds);
        return ds;
    }

    @Test
    void jdbcUserAndTransactionCrudOnH2() {
        DataSource ds = createFreshH2DataSource("cashflow_jdbc_crud");
        JdbcUserRepository userRepo = new JdbcUserRepository(ds);
        JdbcTransactionRepository txRepo = new JdbcTransactionRepository(ds);

        assertTrue(userRepo.findById(null).isEmpty());
        assertTrue(userRepo.findByUsername(null).isEmpty());
        assertFalse(userRepo.deleteById(null));
        assertFalse(userRepo.deleteById(999));

        User alice = userRepo.create("alice", "h1", "Alice", Role.USER);
        alice.setFullName("Alice Updated");
        alice.setPhotoPath("/uploads/a.png");
        userRepo.save(alice);
        assertEquals("Alice Updated", userRepo.findById(alice.getId()).orElseThrow().getFullName());

        User bob = userRepo.save(new User(999, "bob", "h2", "Bob", Role.ADMIN, null));
        assertTrue(bob.getId() > 0);
        assertEquals("Bob", userRepo.findByUsername("BOB").orElseThrow().getFullName());
        assertTrue(userRepo.findByUsername("unknown").isEmpty());
        assertEquals(2, userRepo.findAll().size());
        assertEquals(1, userRepo.findBy(User::isAdmin).size());

        assertTrue(txRepo.findById(null).isEmpty());
        assertTrue(txRepo.findById(999).isEmpty());
        assertFalse(txRepo.deleteById(null));
        assertFalse(txRepo.deleteById(999));

        Transaction t1 = txRepo.create(alice.getId(), "Gaji", 2_000_000L, TransactionType.INCOME, null);
        Transaction t2 = txRepo.save(new Transaction(
                999,
                alice.getId(),
                "Belanja",
                150_000L,
                TransactionType.EXPENSE,
                "/uploads/b.png",
                LocalDateTime.now().plusMinutes(1)
        ));

        t1.setDescription("Gaji Revisi");
        txRepo.save(t1);
        assertEquals("Gaji Revisi", txRepo.findById(t1.getId()).orElseThrow().getDescription());

        List<Transaction> userTxs = txRepo.findByUserId(alice.getId());
        assertEquals(2, userTxs.size());
        assertEquals(t2.getId(), userTxs.getFirst().getId());
        assertEquals(2, txRepo.findAll().size());
        assertEquals(1, txRepo.findBy(tx -> tx.getType() == TransactionType.INCOME).size());

        assertTrue(txRepo.deleteById(t1.getId()));
        assertTrue(txRepo.deleteById(t2.getId()));
        assertTrue(userRepo.deleteById(alice.getId()));
    }

    @Test
    void handlesSqlExceptionsAndMissingGeneratedKeys() throws Exception {
        DataSource failingDs = (DataSource) Proxy.newProxyInstance(
                DataSource.class.getClassLoader(),
                new Class<?>[]{DataSource.class},
                (proxy, method, args) -> {
                    if ("getConnection".equals(method.getName())) {
                        throw new SQLException("boom");
                    }
                    return null;
                }
        );

        assertThrows(IllegalStateException.class, () -> SchemaInitializer.initialize(failingDs));

        JdbcUserRepository failingUserRepo = new JdbcUserRepository(failingDs);
        User sampleUser = new User(0, "u", "p", "n", Role.USER, null);
        assertThrows(IllegalStateException.class, () -> failingUserRepo.save(sampleUser));
        assertThrows(IllegalStateException.class, () -> failingUserRepo.update(sampleUser));
        assertThrows(IllegalStateException.class, () -> failingUserRepo.findById(1));
        assertThrows(IllegalStateException.class, () -> failingUserRepo.findByUsername("u"));
        assertThrows(IllegalStateException.class, failingUserRepo::findAll);
        assertThrows(IllegalStateException.class, () -> failingUserRepo.deleteById(1));

        JdbcTransactionRepository failingTxRepo = new JdbcTransactionRepository(failingDs);
        Transaction sampleTx = new Transaction(0, 1, "d", 100L, TransactionType.INCOME, null, LocalDateTime.now());
        assertThrows(IllegalStateException.class, () -> failingTxRepo.save(sampleTx));
        assertThrows(IllegalStateException.class, () -> failingTxRepo.update(sampleTx));
        assertThrows(IllegalStateException.class, () -> failingTxRepo.findById(1));
        assertThrows(IllegalStateException.class, () -> failingTxRepo.findByUserId(1));
        assertThrows(IllegalStateException.class, failingTxRepo::findAll);
        assertThrows(IllegalStateException.class, () -> failingTxRepo.deleteById(1));

        DataSource emptyKeysDs = mock(DataSource.class);
        Connection conn = mock(Connection.class);
        PreparedStatement ps = mock(PreparedStatement.class);
        ResultSet emptyKeys = mock(ResultSet.class);
        when(emptyKeysDs.getConnection()).thenReturn(conn);
        when(conn.prepareStatement(anyString(), anyInt())).thenReturn(ps);
        when(ps.getGeneratedKeys()).thenReturn(emptyKeys);
        when(emptyKeys.next()).thenReturn(false);

        assertThrows(IllegalStateException.class, () -> new JdbcUserRepository(emptyKeysDs).save(sampleUser));
        assertThrows(IllegalStateException.class, () -> new JdbcTransactionRepository(emptyKeysDs).save(sampleTx));
    }
}
