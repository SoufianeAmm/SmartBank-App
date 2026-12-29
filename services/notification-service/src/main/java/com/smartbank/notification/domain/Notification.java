package com.smartbank.notification.domain;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

/**
 * Notification destinée à un client SmartBank.
 *
 * Deux façons d'adresser une notification :
 * <ul>
 *   <li>{@code customerId} : le destinataire est connu via l'événement Kafka ;</li>
 *   <li>{@code iban} : seul le compte est connu (les événements de virement ne portent pas
 *       encore de customerId) ; au moment de la lecture, {@code GET /api/notifications/me}
 *       rattache ces lignes aux comptes du client connecté.</li>
 * </ul>
 *
 * {@code email} est renseigné quand l'événement transporte l'adresse (customer.created) :
 * un email HTML est alors envoyé vers Mailpit et {@code emailSent} mémorise le résultat.
 */
@Entity
@Table(name = "notifications", indexes = {
        @Index(name = "idx_notifications_customer", columnList = "customerId"),
        @Index(name = "idx_notifications_iban", columnList = "iban")
})
public class Notification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Identifiant interne du client destinataire (customer-service) ; null si inconnu. */
    @Column(name = "customerId")
    private Long customerId;

    /** IBAN du compte destinataire ; null si la notification est rattachée à un client directement. */
    private String iban;

    @Column(nullable = false, length = 30)
    @Enumerated(EnumType.STRING)
    private NotificationType type;

    @Column(nullable = false, length = 120)
    private String title;

    @Column(nullable = false, length = 1000)
    private String message;

    /** Adresse email du destinataire si elle était portée par l'événement ; null sinon. */
    private String email;

    /** Identifiant externe de référence (transferId, n° de demande de crédit, nom du relevé...). */
    private String reference;

    @Column(nullable = false)
    private boolean emailSent;

    @Column(name = "is_read", nullable = false)
    private boolean read;

    @Column(nullable = false, updatable = false)
    private Instant occurredAt;

    /** Filet de sécurité : une notification enregistrée sans date reçoit l'instant de l'insertion. */
    @PrePersist
    void onCreate() {
        if (occurredAt == null) {
            occurredAt = Instant.now();
        }
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getCustomerId() {
        return customerId;
    }

    public void setCustomerId(Long customerId) {
        this.customerId = customerId;
    }

    public String getIban() {
        return iban;
    }

    public void setIban(String iban) {
        this.iban = iban;
    }

    public NotificationType getType() {
        return type;
    }

    public void setType(NotificationType type) {
        this.type = type;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getReference() {
        return reference;
    }

    public void setReference(String reference) {
        this.reference = reference;
    }

    public boolean isEmailSent() {
        return emailSent;
    }

    public void setEmailSent(boolean emailSent) {
        this.emailSent = emailSent;
    }

    public boolean isRead() {
        return read;
    }

    public void setRead(boolean read) {
        this.read = read;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }

    public void setOccurredAt(Instant occurredAt) {
        this.occurredAt = occurredAt;
    }
}
