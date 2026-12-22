package com.smartbank.customer.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Test d'intégration sur un VRAI PostgreSQL (conteneur jetable lancé par Testcontainers) :
 * la requête JPQL de recherche et les contraintes d'unicité (email, CIN, utilisateur Keycloak).
 */
@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=create-drop")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers
class CustomerRepositoryIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired
    CustomerRepository repository;

    private static final PageRequest FIRST_PAGE = PageRequest.of(0, 20, Sort.by("id"));

    private Customer customer(String firstName, String lastName, String email, String nationalId) {
        Customer c = new Customer();
        c.setFirstName(firstName);
        c.setLastName(lastName);
        c.setEmail(email);
        c.setNationalId(nationalId);
        return c;
    }

    private void saveSamples() {
        repository.saveAndFlush(customer("Sara", "Alaoui", "sara@mail.com", "AB123456"));
        repository.saveAndFlush(customer("Youssef", "Bennani", "youssef@demo.ma", "CD654321"));
        repository.saveAndFlush(customer("Salma", "Idrissi", "salma@mail.com", "EF111222"));
    }

    @Test
    void search_isCaseInsensitiveOnNames() {
        saveSamples();

        Page<Customer> page = repository.search("ALAOUI", FIRST_PAGE);

        assertThat(page.getContent()).extracting(Customer::getFirstName).containsExactly("Sara");
    }

    @Test
    void search_matchesPartOfEmailOrNationalId() {
        saveSamples();

        assertThat(repository.search("mail.com", FIRST_PAGE).getContent())
                .extracting(Customer::getFirstName).containsExactly("Sara", "Salma");
        assertThat(repository.search("cd654", FIRST_PAGE).getContent())
                .extracting(Customer::getLastName).containsExactly("Bennani");
    }

    @Test
    void search_isPaginated() {
        saveSamples();

        Page<Customer> page = repository.search("a", PageRequest.of(0, 2, Sort.by("id")));

        assertThat(page.getTotalElements()).isEqualTo(3);
        assertThat(page.getContent()).hasSize(2);
        assertThat(page.getTotalPages()).isEqualTo(2);
    }

    @Test
    void search_returnsNothingWhenNoMatch() {
        saveSamples();

        assertThat(repository.search("zzz", FIRST_PAGE)).isEmpty();
    }

    @Test
    void duplicateNationalId_isRefusedByTheDatabase() {
        repository.saveAndFlush(customer("Sara", "Alaoui", "sara@mail.com", "AB123456"));

        assertThatThrownBy(() -> repository.saveAndFlush(customer("Autre", "Client", "autre@mail.com", "AB123456")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void duplicateEmail_isRefusedByTheDatabase() {
        repository.saveAndFlush(customer("Sara", "Alaoui", "sara@mail.com", "AB123456"));

        assertThatThrownBy(() -> repository.saveAndFlush(customer("Autre", "Client", "sara@mail.com", "CD000001")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void keycloakUserId_isUniqueAndSearchable() {
        Customer sara = customer("Sara", "Alaoui", "sara@mail.com", "AB123456");
        sara.setKeycloakUserId("kc-1");
        repository.saveAndFlush(sara);

        assertThat(repository.existsByKeycloakUserId("kc-1")).isTrue();
        assertThat(repository.findByKeycloakUserId("kc-1")).get()
                .extracting(Customer::getEmail).isEqualTo("sara@mail.com");

        Customer other = customer("Autre", "Client", "autre@mail.com", "CD000001");
        other.setKeycloakUserId("kc-1");
        assertThatThrownBy(() -> repository.saveAndFlush(other)).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void severalCustomersWithoutKeycloakUser_areAllowed() {
        repository.saveAndFlush(customer("Sara", "Alaoui", "sara@mail.com", "AB123456"));
        repository.saveAndFlush(customer("Autre", "Client", "autre@mail.com", "CD000001"));

        assertThat(repository.count()).isEqualTo(2);
    }
}
