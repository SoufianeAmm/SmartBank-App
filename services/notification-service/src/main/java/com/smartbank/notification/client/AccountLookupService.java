package com.smartbank.notification.client;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.smartbank.common.web.BusinessException;

import feign.FeignException;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;

/**
 * Résolution des comptes du client connecté (resilience identique à
 * {@link CustomerLookupService}). Un utilisateur sans profil client (agent/admin)
 * ou sans compte obtient une liste vide (404 = cas normal, pas une panne).
 */
@Service
public class AccountLookupService {

    private static final Logger log = LoggerFactory.getLogger(AccountLookupService.class);

    private final AccountClient accountClient;

    public AccountLookupService(AccountClient accountClient) {
        this.accountClient = accountClient;
    }

    /** IBANs des comptes du client connecté ; liste vide si aucun compte. */
    @CircuitBreaker(name = "account-service", fallbackMethod = "myAccountsDown")
    @Retry(name = "account-service")
    public List<AccountClient.AccountSummary> myAccounts() {
        try {
            return accountClient.me();
        } catch (FeignException.NotFound e) {
            // L'utilisateur n'a pas (encore) de compte : cas normal.
            return List.of();
        }
    }

    @SuppressWarnings("unused")
    private List<AccountClient.AccountSummary> myAccountsDown(Throwable cause) {
        log.warn("account-service indisponible (comptes courants) : {}", cause.toString());
        throw new BusinessException("ACCOUNT_SERVICE_UNAVAILABLE",
                "Impossible de vérifier les comptes pour le moment, réessayez plus tard");
    }
}
