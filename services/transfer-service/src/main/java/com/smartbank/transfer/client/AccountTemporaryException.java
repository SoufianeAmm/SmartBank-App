package com.smartbank.transfer.client;

/**
 * Conflit passager côté account-service (modification concurrente du solde,
 * même operationId en cours de traitement). Rejouer est sans risque grâce à
 * l'operationId : Resilience4J la réessaie.
 */
public class AccountTemporaryException extends RuntimeException {

    private final String code;

    public AccountTemporaryException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
