package com.smartbank.account.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Test d'intégration sur un VRAI PostgreSQL (conteneur jetable lancé par Testcontainers) :
 * vérifie ce que les mocks ne peuvent pas vérifier, le verrouillage optimiste du solde,
 * l'unicité de l'operationId (idempotence) et de l'IBAN, et la précision des montants.
 */
@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=create-drop")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers
class AccountRepositoryIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired
    AccountRepository accounts;

    @Autowired
    AccountOperationRepository operations;

    @Autowired
    TestEntityManager em;

    private static final String IBAN_1 = "MA649997800000000000000000001";
    private static final String IBAN_2 = "MA649997800000000000000000002";

    private Account account(String iban, Long customerId, String balance) {
        Account a = new Account();
        a.setIban(iban);
        a.setCustomerId(customerId);
        a.setType(AccountType.CURRENT);
        a.setBalance(new BigDecimal(balance));
        return a;
    }

    @Test
    void concurrentUpdateOfTheSameAccount_isRejectedByVersion() {
        Long id = accounts.saveAndFlush(account(IBAN_1, 1L, "1000.00")).getId();
        em.clear();

        // Deux lectures du même compte, comme deux requêtes HTTP simultanées.
        Account first = accounts.findById(id).orElseThrow();
        em.detach(first);
        Account second = accounts.findById(id).orElseThrow();

        second.debit(new BigDecimal("300.00"));
        accounts.saveAndFlush(second); // version 0 -> 1

        first.debit(new BigDecimal("900.00")); // calculé sur un solde périmé
        assertThatThrownBy(() -> accounts.saveAndFlush(first))
                .isInstanceOf(OptimisticLockingFailureException.class);
    }

    @Test
    void sameOperationIdTwice_isRefusedByTheDatabase() {
        Account a = accounts.saveAndFlush(account(IBAN_1, 1L, "100.00"));
        operations.saveAndFlush(new AccountOperation("op-1", a, OperationType.CREDIT, BigDecimal.TEN, null));

        assertThatThrownBy(() -> operations.saveAndFlush(
                new AccountOperation("op-1", a, OperationType.DEBIT, BigDecimal.ONE, null)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void duplicateIban_isRefusedByTheDatabase() {
        accounts.saveAndFlush(account(IBAN_1, 1L, "0.00"));

        assertThatThrownBy(() -> accounts.saveAndFlush(account(IBAN_1, 2L, "0.00")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void amountsKeepTwoDecimals() {
        Long id = accounts.saveAndFlush(account(IBAN_1, 1L, "1234.56")).getId();
        em.clear();

        Account reloaded = accounts.findById(id).orElseThrow();
        assertThat(reloaded.getBalance()).isEqualByComparingTo("1234.56");
        assertThat(reloaded.getBalance().scale()).isEqualTo(2);
        assertThat(reloaded.getCurrency()).isEqualTo("MAD");
        assertThat(reloaded.getStatus()).isEqualTo(AccountStatus.ACTIVE);
    }

    @Test
    void findByIbanAndByCustomer() {
        accounts.saveAndFlush(account(IBAN_2, 7L, "0.00"));
        accounts.saveAndFlush(account(IBAN_1, 7L, "0.00"));
        accounts.saveAndFlush(account("MA649997800000000000000000003", 8L, "0.00"));

        assertThat(accounts.findByIban(IBAN_1)).isPresent();
        assertThat(accounts.existsByIban("MA000000000000000000000000000")).isFalse();
        List<Account> mine = accounts.findByCustomerIdOrderByIdAsc(7L);
        assertThat(mine).extracting(Account::getIban).containsExactly(IBAN_2, IBAN_1);
    }

    @Test
    void operationsArePagedNewestFirst() {
        Account a = accounts.saveAndFlush(account(IBAN_1, 1L, "0.00"));
        for (int i = 1; i <= 3; i++) {
            a.credit(BigDecimal.TEN);
            operations.saveAndFlush(new AccountOperation("op-" + i, a, OperationType.CREDIT, BigDecimal.TEN, "n" + i));
        }

        Page<AccountOperation> page = operations.findByAccount(a,
                PageRequest.of(0, 2, Sort.by(Sort.Direction.DESC, "createdAt", "id")));

        assertThat(page.getTotalElements()).isEqualTo(3);
        assertThat(page.getContent()).extracting(AccountOperation::getOperationId).containsExactly("op-3", "op-2");
        assertThat(page.getContent().get(0).getBalanceAfter()).isEqualByComparingTo("30.00");
    }
}
