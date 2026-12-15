package com.smartbank.transfer.client;

import java.math.BigDecimal;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

/**
 * Appels synchrones vers account-service (résolu via Eureka).
 * Le JWT de l'utilisateur est propagé automatiquement (FeignTokenRelayAutoConfiguration),
 * donc account-service vérifie lui-même que le compte débité appartient bien à l'utilisateur.
 */
@FeignClient(name = "account-service", configuration = AccountClientConfig.class)
public interface AccountClient {

    @PostMapping("/api/accounts/{iban}/debit")
    OperationResult debit(@PathVariable("iban") String iban, @RequestBody OperationRequest request);

    @PostMapping("/api/accounts/{iban}/credit")
    OperationResult credit(@PathVariable("iban") String iban, @RequestBody OperationRequest request);

    /** Même contrat que account-service : operationId rend l'opération idempotente. */
    record OperationRequest(String operationId, BigDecimal amount, String reference) {
    }

    record OperationResult(String operationId, String iban, String type, BigDecimal amount,
            BigDecimal balanceAfter) {
    }
}
