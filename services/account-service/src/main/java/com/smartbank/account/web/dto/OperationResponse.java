package com.smartbank.account.web.dto;

import java.math.BigDecimal;
import java.time.Instant;

import com.smartbank.account.domain.AccountOperation;
import com.smartbank.account.domain.OperationType;

public record OperationResponse(
        String operationId,
        String iban,
        OperationType type,
        BigDecimal amount,
        BigDecimal balanceAfter,
        String reference,
        Instant createdAt) {

    public static OperationResponse from(AccountOperation op) {
        return new OperationResponse(op.getOperationId(), op.getAccount().getIban(), op.getType(), op.getAmount(),
                op.getBalanceAfter(), op.getReference(), op.getCreatedAt());
    }
}
