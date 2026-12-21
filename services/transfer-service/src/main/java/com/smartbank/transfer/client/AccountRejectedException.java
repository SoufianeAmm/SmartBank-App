package com.smartbank.transfer.client;

import com.smartbank.common.web.BusinessException;

/**
 * account-service a REFUSÉ l'opération pour une raison métier
 * (solde insuffisant, compte inexistant, bloqué, pas propriétaire...).
 * Hérite de BusinessException : Resilience4J ne la réessaie pas et le circuit breaker
 * ne la compte pas comme une panne (cf. ignore-exceptions dans le Config Server).
 */
public class AccountRejectedException extends BusinessException {

    /** Statut HTTP renvoyé par account-service (422 par défaut : refus métier sur un compte accessible). */
    private final int httpStatus;

    public AccountRejectedException(String code, String message) {
        this(code, message, 422);
    }

    public AccountRejectedException(String code, String message, int httpStatus) {
        super(code, message);
        this.httpStatus = httpStatus;
    }

    public int getHttpStatus() {
        return httpStatus;
    }

    /**
     * Vrai si le compte est inexistant OU n'appartient pas à l'appelant (401/403/404 :
     * account-service répond 404 dans les deux cas pour ne pas révéler l'existence du compte).
     * Dans ce cas, aucune opération n'a eu lieu sur un compte de l'appelant.
     */
    public boolean isAccountInaccessible() {
        return httpStatus == 401 || httpStatus == 403 || httpStatus == 404;
    }
}
