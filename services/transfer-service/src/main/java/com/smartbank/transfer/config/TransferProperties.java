package com.smartbank.transfer.config;

import java.math.BigDecimal;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * Plafonds de virement, lus dans le Config Server (transfer-service.yml : smartbank.transfers.*).
 */
@Validated
@ConfigurationProperties(prefix = "smartbank.transfers")
public record TransferProperties(
        @NotNull @Positive BigDecimal maxAmountPerTransfer,
        @NotNull @Positive BigDecimal dailyLimit,
        @NotNull String currency) {

    public TransferProperties {
        if (currency == null || currency.isBlank()) {
            currency = "MAD";
        }
    }
}
