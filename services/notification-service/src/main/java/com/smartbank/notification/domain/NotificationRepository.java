package com.smartbank.notification.domain;

import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Requêtes de lecture de {@link Notification}.
 *
 * Une notification est visible par le client connecté si elle est adressée à son
 * customerId OU à l'un de ses IBAN (virements : le customerId n'est pas encore porté
 * par les événements, il est reconstruit côté lecture via account-service).
 * Les combinaisons sont gérées côté service selon ce qui a pu être résolu.
 */
public interface NotificationRepository extends JpaRepository<Notification, Long> {

    Page<Notification> findByCustomerIdOrIbanIn(Long customerId, List<String> ibans, Pageable pageable);

    Page<Notification> findByCustomerId(Long customerId, Pageable pageable);

    Page<Notification> findByIbanIn(List<String> ibans, Pageable pageable);

    long countByCustomerIdAndReadFalse(Long customerId);

    long countByIbanInAndReadFalse(List<String> ibans);

    /** Compteur de non-lues quand customerId ET les IBANs sont connus. */
    @Query("select count(n) from Notification n "
            + "where (n.customerId = :customerId or n.iban in :ibans) and n.read = false")
    long countUnread(@Param("customerId") Long customerId, @Param("ibans") List<String> ibans);
}
