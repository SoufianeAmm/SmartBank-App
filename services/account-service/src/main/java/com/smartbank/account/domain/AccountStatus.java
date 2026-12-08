package com.smartbank.account.domain;

public enum AccountStatus {
    ACTIVE,
    /** Bloqué par un agent : aucune opération possible, réactivable. */
    BLOCKED,
    /** Clôturé définitivement (solde nul obligatoire). */
    CLOSED
}
