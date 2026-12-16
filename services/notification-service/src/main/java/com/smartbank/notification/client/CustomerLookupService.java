package com.smartbank.notification.client;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.smartbank.common.web.BusinessException;
import com.smartbank.common.web.ResourceNotFoundException;

import feign.FeignException;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;

/**
 * Résolution du client connecté avec résilience (pattern de référence
 * account-service/.../CustomerLookupService) :
 * - @Retry : réessaie 3 fois en cas d'erreur réseau/5xx,
 * - @CircuitBreaker : coupe les appels si customer-service échoue trop souvent,
 * - fallback : erreur claire (CUSTOMER_SERVICE_UNAVAILABLE) au lieu d'un 500 brut.
 * Les paramètres (seuils, délais) sont dans le Config Server
 * (resilience4j.*.instances.customer-service).
 */
@Service
public class CustomerLookupService {

    private static final Logger log = LoggerFactory.getLogger(CustomerLookupService.class);

    private final CustomerClient customerClient;

    public CustomerLookupService(CustomerClient customerClient) {
        this.customerClient = customerClient;
    }

    /** Client correspondant à l'utilisateur connecté (JWT propagé par Feign). */
    @CircuitBreaker(name = "customer-service", fallbackMethod = "currentCustomerDown")
    @Retry(name = "customer-service")
    public CustomerClient.CustomerSummary currentCustomer() {
        try {
            return customerClient.me();
        } catch (FeignException.NotFound e) {
            // 404 = erreur métier (profil inexistant, ex. agent/admin), pas une panne.
            throw new ResourceNotFoundException("Profil client", "utilisateur connecté");
        }
    }

    @SuppressWarnings("unused")
    private CustomerClient.CustomerSummary currentCustomerDown(Throwable cause) {
        if (cause instanceof ResourceNotFoundException notFound) {
            throw notFound;
        }
        log.warn("customer-service indisponible (profil courant) : {}", cause.toString());
        throw new BusinessException("CUSTOMER_SERVICE_UNAVAILABLE",
                "Impossible de vérifier le client pour le moment, réessayez plus tard");
    }
}
