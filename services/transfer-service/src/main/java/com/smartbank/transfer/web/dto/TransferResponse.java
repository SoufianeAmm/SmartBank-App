package com.smartbank.transfer.web.dto;

import java.math.BigDecimal;
import java.time.Instant;

import com.smartbank.transfer.domain.Transfer;
import com.smartbank.transfer.domain.TransferStatus;

public record TransferResponse(
        String id,
        String sourceIban,
        String targetIban,
        BigDecimal amount,
        String currency,
        String label,
        TransferStatus status,
        String failureCode,
        String failureReason,
        Instant createdAt,
        Instant updatedAt) {

    public static TransferResponse from(Transfer t) {
        return new TransferResponse(t.getId(), t.getSourceIban(), t.getTargetIban(), t.getAmount(), t.getCurrency(),
                t.getLabel(), t.getStatus(), t.getFailureCode(), t.getFailureReason(), t.getCreatedAt(),
                t.getUpdatedAt());
    }
}
