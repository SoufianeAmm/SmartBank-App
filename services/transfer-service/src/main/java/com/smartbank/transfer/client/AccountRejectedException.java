package com.smartbank.transfer.client;

import com.smartbank.common.web.BusinessException;

/**
 * account-service a REFUSÉ l'opération pour une raison métier
 * (solde insuffisant, compte inexistant, bloqué, pas propriétaire...).
 * Hérite de BusinessException : Resilience4J ne la réessaie pas et le circuit breaker
 * ne la compte pas comme une panne (cf. ignore-exceptions dans le Config Server).
 */
public class AccountRejectedException extends BusinessException {

    public AccountRejectedException(String code, String message) {
        super(code, message);
    }
}
