package com.smartbank.loan.domain;
import java.math.BigDecimal;
import java.time.Instant;
import jakarta.persistence.*;
@Entity @Table(name="loan_requests", indexes=@Index(name="idx_loan_customer_created",columnList="customer_id, created_at"))
public class LoanRequest {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @Column(name="customer_id",nullable=false) private Long customerId;
    @Column(nullable=false,precision=17,scale=2) private BigDecimal amount;
    @Column(name="duration_months",nullable=false) private int durationMonths;
    @Column(name="monthly_income",nullable=false,precision=17,scale=2) private BigDecimal monthlyIncome;
    @Column(name="existing_monthly_debt",nullable=false,precision=17,scale=2) private BigDecimal existingMonthlyDebt;
    @Column(name="monthly_payment",nullable=false,precision=17,scale=2) private BigDecimal monthlyPayment;
    @Enumerated(EnumType.STRING) @Column(nullable=false,length=16) private LoanStatus status;
    @Column(length=500) private String decisionReason;
    @Column(name="created_at",nullable=false,updatable=false) private Instant createdAt;
    @Column(name="decided_at") private Instant decidedAt;
    @Version private Long version;
    protected LoanRequest(){}
    public LoanRequest(Long customerId,BigDecimal amount,int months,BigDecimal income,BigDecimal debt,BigDecimal payment){this.customerId=customerId;this.amount=amount;this.durationMonths=months;this.monthlyIncome=income;this.existingMonthlyDebt=debt;this.monthlyPayment=payment;this.status=LoanStatus.PENDING;this.createdAt=Instant.now();}
    public void decide(boolean approved,String reason){if(status!=LoanStatus.PENDING)throw new IllegalStateException("Demande déjà décidée");status=approved?LoanStatus.APPROVED:LoanStatus.REJECTED;decisionReason=reason;decidedAt=Instant.now();}
    public Long getId(){return id;} public Long getCustomerId(){return customerId;} public BigDecimal getAmount(){return amount;} public int getDurationMonths(){return durationMonths;} public BigDecimal getMonthlyIncome(){return monthlyIncome;} public BigDecimal getExistingMonthlyDebt(){return existingMonthlyDebt;} public BigDecimal getMonthlyPayment(){return monthlyPayment;} public LoanStatus getStatus(){return status;} public String getDecisionReason(){return decisionReason;} public Instant getCreatedAt(){return createdAt;} public Instant getDecidedAt(){return decidedAt;}
}
