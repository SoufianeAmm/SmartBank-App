package com.smartbank.notification.domain;

/**
 * Types de notifications. La liste reflète les topics Kafka consommés
 * (cf. README, table des topics : notification est consommateur des 6 événements).
 */
public enum NotificationType {
    WELCOME,
    ACCOUNT_CREATED,
    TRANSFER_COMPLETED,
    TRANSFER_FAILED,
    LOAN_DECIDED,
    STATEMENT_GENERATED
}
