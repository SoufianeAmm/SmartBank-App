package com.smartbank.transfer.client;

import java.math.BigDecimal;

import org.springframework.stereotype.Service;

import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;

/**
 * Accès résilient à account-service.
 * <ul>
 *   <li>@Retry : rejoue les pannes passagères. C'est SANS RISQUE car chaque appel porte un
 *       operationId : account-service ne débite/crédite jamais deux fois la même opération.</li>
 *   <li>@CircuitBreaker : si account-service est en panne, on arrête de l'appeler un moment
 *       (CallNotPermittedException) au lieu d'empiler des requêtes qui échouent.</li>
 *   <li>Timeouts : connect/read configurés pour Feign dans le Config Server.</li>
 * </ul>
 * Pas de fallback ici : c'est la saga (TransferService) qui décide quoi faire d'un échec.
 * Les refus métier ({@link AccountRejectedException}) ne sont ni réessayés ni comptés comme pannes.
 */
@Service
public class AccountGateway {

    private static final String ACCOUNT_SERVICE = "account-service";

    private final AccountClient client;

    public AccountGateway(AccountClient client) {
        this.client = client;
    }

    @CircuitBreaker(name = ACCOUNT_SERVICE)
    @Retry(name = ACCOUNT_SERVICE)
    public AccountClient.OperationResult debit(String iban, String operationId, BigDecimal amount, String reference) {
        return client.debit(iban, new AccountClient.OperationRequest(operationId, amount, reference));
    }

    @CircuitBreaker(name = ACCOUNT_SERVICE)
    @Retry(name = ACCOUNT_SERVICE)
    public AccountClient.OperationResult credit(String iban, String operationId, BigDecimal amount, String reference) {
        return client.credit(iban, new AccountClient.OperationRequest(operationId, amount, reference));
    }
}
