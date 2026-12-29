package com.smartbank.transaction.domain;

import java.math.BigDecimal;
import java.time.Instant;
import jakarta.persistence.*;

@Entity
@Table(name = "transactions", uniqueConstraints = @UniqueConstraint(name = "uk_transaction_transfer_account", columnNames = {"transfer_id", "iban"}), indexes = @Index(name = "idx_transaction_iban_date", columnList = "iban, occurred_at"))
public class Transaction {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "transfer_id", nullable = false, length = 36) private String transferId;
    @Column(nullable = false, length = 34) private String iban;
    @Column(nullable = false, length = 12) private String direction;
    @Column(nullable = false, precision = 17, scale = 2) private BigDecimal amount;
    @Column(nullable = false, length = 3) private String currency;
    @Column(length = 140) private String label;
    @Column(name = "occurred_at", nullable = false) private Instant occurredAt;
    protected Transaction() {}
    public Transaction(String transferId, String iban, String direction, BigDecimal amount, String currency, String label, Instant occurredAt) {
        this.transferId=transferId; this.iban=iban; this.direction=direction; this.amount=amount; this.currency=currency; this.label=label; this.occurredAt=occurredAt;
    }
    public Long getId(){return id;} public String getTransferId(){return transferId;} public String getIban(){return iban;} public String getDirection(){return direction;} public BigDecimal getAmount(){return amount;} public String getCurrency(){return currency;} public String getLabel(){return label;} public Instant getOccurredAt(){return occurredAt;}
}
