package com.smartbank.customer.domain;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CustomerRepository extends JpaRepository<Customer, Long> {

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByNationalId(String nationalId);

    boolean existsByKeycloakUserId(String keycloakUserId);

    Optional<Customer> findByKeycloakUserId(String keycloakUserId);

    /** Recherche agent : nom, prénom, email ou CIN contenant le texte (insensible à la casse). */
    @Query("""
            select c from Customer c
            where lower(c.firstName) like lower(concat('%', :q, '%'))
               or lower(c.lastName) like lower(concat('%', :q, '%'))
               or lower(c.email) like lower(concat('%', :q, '%'))
               or lower(c.nationalId) like lower(concat('%', :q, '%'))
            """)
    Page<Customer> search(@Param("q") String q, Pageable pageable);
}
