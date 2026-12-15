package com.smartbank.transfer.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.EnumSet;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataIntegrityViolationException;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Test d'intégration sur un VRAI PostgreSQL (conteneur jetable lancé par Testcontainers) :
 * vérifie ce que les mocks ne peuvent pas vérifier, la contrainte d'unicité de l'idempotence
 * et la requête du plafond journalier.
 */
@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=create-drop")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers
class TransferRepositoryIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired
    TransferRepository repository;

    private static final String SOURCE = "MA640000000000000000000001";
    private static final String TARGET = "MA640000000000000000000002";

    private Transfer transfer(String key, String amount) {
        return new Transfer(key, "user-1", SOURCE, TARGET, new BigDecimal(amount), "MAD", null);
    }

    @Test
    void sameIdempotencyKeyForSameUser_isRefusedByTheDatabase() {
        repository.saveAndFlush(transfer("key-1", "100"));

        assertThatThrownBy(() -> repository.saveAndFlush(transfer("key-1", "100")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void sameIdempotencyKeyForAnotherUser_isAllowed() {
        repository.saveAndFlush(transfer("key-1", "100"));
        repository.saveAndFlush(new Transfer("key-1", "user-2", SOURCE, TARGET, BigDecimal.TEN, "MAD", null));

        assertThat(repository.count()).isEqualTo(2);
    }

    @Test
    void dailySum_ignoresFailedAndCompensatedTransfers() {
        Transfer completed = transfer("k1", "300");
        completed.markDebited();
        completed.markCompleted();
        Transfer pending = transfer("k2", "200");
        Transfer failed = transfer("k3", "5000");
        failed.markFailed("INSUFFICIENT_FUNDS", "Solde insuffisant");
        repository.saveAllAndFlush(java.util.List.of(completed, pending, failed));

        BigDecimal sum = repository.sumAmountSince(SOURCE, Instant.now().minus(1, ChronoUnit.HOURS),
                EnumSet.of(TransferStatus.FAILED, TransferStatus.COMPENSATED));

        assertThat(sum).isEqualByComparingTo("500");
    }

    @Test
    void dailySum_isZeroWhenNothingToday() {
        BigDecimal sum = repository.sumAmountSince(SOURCE, Instant.now().minus(1, ChronoUnit.HOURS),
                EnumSet.of(TransferStatus.FAILED));

        assertThat(sum).isEqualByComparingTo("0");
    }
}
