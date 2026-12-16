package com.smartbank.notification.client;

import java.util.List;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * Appel vers account-service pour récupérer les comptes du client connecté.
 * Utilisé par {@code GET /api/notifications/me} pour rattacher au client les
 * notifications créées à partir des événements de virement (adressées par IBAN,
 * sans customerId — cf. Notification et les propositions d'évolution du contrat).
 */
@FeignClient(name = "account-service")
public interface AccountClient {

    /** Comptes du client correspondant au JWT propagé (utilisateur connecté). */
    @GetMapping("/api/accounts/me")
    List<AccountSummary> me();

    record AccountSummary(Long id, String iban, Long customerId, String type, String status) {
    }
}
