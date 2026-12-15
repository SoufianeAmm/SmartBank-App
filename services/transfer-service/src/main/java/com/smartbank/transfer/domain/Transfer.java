package com.smartbank.transfer.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;

@Entity
@Table(name = "transfers",
        uniqueConstraints = @UniqueConstraint(name = "uk_transfer_idempotency",
                columnNames = {"initiator_id", "idempotency_key"}),
        indexes = {
                @Index(name = "idx_transfer_source_created", columnList = "source_iban, created_at"),
                @Index(name = "idx_transfer_initiator_created", columnList = "initiator_id, created_at")
        })
public class Transfer {

    /** Identifiant métier, aussi utilisé pour construire les operationId envoyés à account-service. */
    @Id
    @Column(length = 36)
    private String id;

    @Column(name = "idempotency_key", nullable = false, length = 64)
    private String idempotencyKey;

    /** "sub" du JWT de l'utilisateur qui a demandé le virement. */
    @Column(name = "initiator_id", nullable = false)
    private String initiatorId;

    @Column(name = "source_iban", nullable = false, length = 34)
    private String sourceIban;

    @Column(name = "target_iban", nullable = false, length = 34)
    private String targetIban;

    @Column(nullable = false, precision = 17, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(length = 140)
    private String label;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TransferStatus status;

    /** Code d'erreur (ex. INSUFFICIENT_FUNDS) quand le virement échoue. */
    @Column(length = 64)
    private String failureCode;

    @Column(length = 255)
    private String failureReason;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    private Instant updatedAt;

    /** Long (et non long) : null = nouvelle entité, Spring Data fait alors un persist direct. */
    @Version
    private Long version;

    protected Transfer() {
        // JPA
    }

    public Transfer(String idempotencyKey, String initiatorId, String sourceIban, String targetIban,
            BigDecimal amount, String currency, String label) {
        this.id = UUID.randomUUID().toString();
        this.idempotencyKey = idempotencyKey;
        this.initiatorId = initiatorId;
        this.sourceIban = sourceIban;
        this.targetIban = targetIban;
        this.amount = amount;
        this.currency = currency;
        this.label = label;
        this.status = TransferStatus.PENDING;
    }

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
        updatedAt = createdAt;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }

    // ---------------------------------------------------------------- transitions de la saga

    public void markDebited() {
        requireStatus(TransferStatus.PENDING);
        status = TransferStatus.DEBITED;
    }

    public void markCompleted() {
        requireStatus(TransferStatus.DEBITED);
        status = TransferStatus.COMPLETED;
    }

    /** Débit refusé : rien n'a bougé, le virement est simplement refusé. */
    public void markFailed(String code, String reason) {
        requireStatus(TransferStatus.PENDING);
        status = TransferStatus.FAILED;
        setFailure(code, reason);
    }

    /** Crédit refusé après un débit réussi : il faut rembourser le compte source. */
    public void startCompensation(String code, String reason) {
        requireStatus(TransferStatus.DEBITED);
        status = TransferStatus.COMPENSATING;
        setFailure(code, reason);
    }

    public void markCompensated() {
        requireStatus(TransferStatus.COMPENSATING);
        status = TransferStatus.COMPENSATED;
    }

    /** Même demande (rejeu avec la même Idempotency-Key) ? */
    public boolean isSameRequest(String source, String target, BigDecimal otherAmount) {
        return sourceIban.equals(source) && targetIban.equals(target) && amount.compareTo(otherAmount) == 0;
    }

    public String debitOperationId() {
        return id + "-D";
    }

    public String creditOperationId() {
        return id + "-C";
    }

    public String refundOperationId() {
        return id + "-R";
    }

    private void setFailure(String code, String reason) {
        failureCode = code;
        failureReason = reason == null ? null : reason.substring(0, Math.min(reason.length(), 255));
    }

    private void requireStatus(TransferStatus expected) {
        if (status != expected) {
            throw new IllegalStateException("Transition invalide : virement " + id + " est " + status
                    + ", attendu " + expected);
        }
    }

    // ---------------------------------------------------------------- getters

    public String getId() {
        return id;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public String getInitiatorId() {
        return initiatorId;
    }

    public String getSourceIban() {
        return sourceIban;
    }

    public String getTargetIban() {
        return targetIban;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getCurrency() {
        return currency;
    }

    public String getLabel() {
        return label;
    }

    public TransferStatus getStatus() {
        return status;
    }

    public String getFailureCode() {
        return failureCode;
    }

    public String getFailureReason() {
        return failureReason;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
