package com.smartbank.notification.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * Appel vers customer-service pour identifier le client connecté, résolu via Eureka
 * (name = spring.application.name). Le JWT de l'utilisateur est propagé automatiquement
 * (cf. FeignTokenRelayAutoConfiguration) : cet appel ne fonctionne que dans le contexte
 * d'une requête HTTP authentifiée (jamais depuis un thread consommateur Kafka).
 */
@FeignClient(name = "customer-service")
public interface CustomerClient {

    /** Profil du client correspondant au JWT propagé (utilisateur connecté). */
    @GetMapping("/api/customers/me")
    CustomerSummary me();

    record CustomerSummary(Long id, String firstName, String lastName, String email) {
    }
}
