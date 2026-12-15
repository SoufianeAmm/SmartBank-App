package com.smartbank.transfer.domain;

/**
 * États de la saga de virement.
 *
 * <pre>
 * PENDING ──débit OK──► DEBITED ──crédit OK──► COMPLETED
 *    │                     │
 *    │ débit refusé        │ crédit refusé
 *    ▼                     ▼
 *  FAILED            COMPENSATING ──remboursement OK──► COMPENSATED
 * </pre>
 *
 * PENDING, DEBITED et COMPENSATING sont des états intermédiaires : si un service
 * est en panne, le virement y reste et peut être repris (POST /api/transfers/{id}/resume).
 * Chaque étape est idempotente côté account-service (operationId), donc une reprise
 * ne débite ni ne crédite jamais deux fois.
 */
public enum TransferStatus {
    PENDING,
    DEBITED,
    COMPENSATING,
    COMPLETED,
    FAILED,
    COMPENSATED;

    public boolean isFinal() {
        return this == COMPLETED || this == FAILED || this == COMPENSATED;
    }
}
