package com.smartbank.notification.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Test d'intégration sur un VRAI PostgreSQL (conteneur jetable lancé par Testcontainers) :
 * vérifie le rattachement des notifications par customerId OU par IBAN (virements) ainsi
 * que les compteurs de non-lues, ce que les mocks ne peuvent pas vérifier.
 */
@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=create-drop")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers
class NotificationRepositoryIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired
    NotificationRepository repository;

    private static final PageRequest PAGE = PageRequest.of(0, 20, Sort.by(Sort.Direction.DESC, "occurredAt"));

    private static Notification notification(Long customerId, String iban, boolean read, Instant occurredAt) {
        Notification n = new Notification();
        n.setCustomerId(customerId);
        n.setIban(iban);
        n.setType(NotificationType.TRANSFER_COMPLETED);
        n.setTitle("Virement effectué");
        n.setMessage("Test");
        n.setOccurredAt(occurredAt);
        n.setRead(read);
        return n;
    }

    @Test
    void savesNotificationWithoutExplicitDate_andStampsInsertionTime() {
        Instant before = Instant.now().minusSeconds(1);

        Notification saved = repository.saveAndFlush(notification(7L, null, false, null));

        assertThat(saved.getOccurredAt()).isNotNull().isAfter(before);
    }

    @Test
    void findsNotificationsByCustomerIdOrByIban_orderedByMostRecentFirst() {
        Instant base = Instant.parse("2026-12-16T10:00:00Z");
        Notification byCustomer = notification(7L, null, false, base);            // la plus ancienne
        Notification byIban = notification(null, "IBAN-A", false, base.plusSeconds(60));
        Notification both = notification(7L, "IBAN-A", true, base.plusSeconds(120)); // la plus récente
        Notification other = notification(9L, "IBAN-OTHER", false, base.plusSeconds(180));
        repository.saveAll(List.of(byCustomer, byIban, both, other));
        repository.flush();

        var page = repository.findByCustomerIdOrIbanIn(7L, List.of("IBAN-A"), PAGE);

        assertThat(page.getContent()).extracting(Notification::getOccurredAt)
                .containsExactly(base.plusSeconds(120), base.plusSeconds(60), base);
        assertThat(page.getContent()).extracting(Notification::getId)
                .doesNotContain(other.getId());
    }

    @Test
    void queriesByCustomerIdOnly_whenNoIbanResolved() {
        Instant base = Instant.parse("2026-12-16T10:00:00Z");
        repository.saveAll(List.of(
                notification(7L, null, false, base),
                notification(null, "IBAN-A", false, base)));
        repository.flush();

        var page = repository.findByCustomerId(7L, PAGE);

        assertThat(page.getContent()).hasSize(1);
        assertThat(page.getContent().get(0).getCustomerId()).isEqualTo(7L);
    }

    @Test
    void queriesByIbansOnly_whenNoCustomerIdResolved() {
        Instant base = Instant.parse("2026-12-16T10:00:00Z");
        repository.saveAll(List.of(
                notification(7L, null, false, base),
                notification(null, "IBAN-A", false, base)));
        repository.flush();

        var page = repository.findByIbanIn(List.of("IBAN-A"), PAGE);

        assertThat(page.getContent()).hasSize(1);
        assertThat(page.getContent().get(0).getIban()).isEqualTo("IBAN-A");
    }

    @Test
    void countUnread_combinesCustomerIdAndIbans_andCountsOnlyUnread() {
        Instant base = Instant.parse("2026-12-16T10:00:00Z");
        repository.saveAll(List.of(
                notification(7L, null, false, base),                          // non lue, à moi
                notification(null, "IBAN-A", false, base),                    // non lue, à moi (IBAN)
                notification(7L, "IBAN-A", true, base),                       // déjà lue, à moi
                notification(9L, "IBAN-OTHER", false, base)));                // non lue, pas à moi
        repository.flush();

        assertThat(repository.countUnread(7L, List.of("IBAN-A"))).isEqualTo(2);
        assertThat(repository.countByCustomerIdAndReadFalse(7L)).isEqualTo(1);
        assertThat(repository.countByIbanInAndReadFalse(List.of("IBAN-A"))).isEqualTo(1);
    }

    @Test
    void countUnread_withUnknownCustomerAndIbans_isZero() {
        Instant base = Instant.parse("2026-12-16T10:00:00Z");
        repository.save(notification(7L, "IBAN-A", false, base));
        repository.flush();

        assertThat(repository.countUnread(99L, List.of("IBAN-UNKNOWN"))).isZero();
    }
}
