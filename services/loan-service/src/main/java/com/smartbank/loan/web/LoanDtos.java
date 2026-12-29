package com.smartbank.loan.web;
import java.math.BigDecimal; import java.time.Instant; import com.smartbank.loan.domain.*; import jakarta.validation.constraints.*;
public final class LoanDtos { private LoanDtos(){}
 public record SimulationRequest(@NotNull @Positive @Digits(integer=15,fraction=2) BigDecimal amount,@Min(1) int durationMonths,@NotNull @Positive BigDecimal monthlyIncome,@NotNull @DecimalMin("0.00") BigDecimal existingMonthlyDebt){}
 public record DecisionRequest(boolean approved,@Size(max=500) String reason){}
 public record SimulationResponse(BigDecimal amount,int durationMonths,BigDecimal monthlyPayment,BigDecimal totalInterest,BigDecimal debtRatio,boolean withinConfiguredRatio){}
 public record LoanResponse(Long id,Long customerId,BigDecimal amount,int durationMonths,BigDecimal monthlyIncome,BigDecimal existingMonthlyDebt,BigDecimal monthlyPayment,LoanStatus status,String decisionReason,Instant createdAt,Instant decidedAt){public static LoanResponse from(LoanRequest l){return new LoanResponse(l.getId(),l.getCustomerId(),l.getAmount(),l.getDurationMonths(),l.getMonthlyIncome(),l.getExistingMonthlyDebt(),l.getMonthlyPayment(),l.getStatus(),l.getDecisionReason(),l.getCreatedAt(),l.getDecidedAt());}}
}
