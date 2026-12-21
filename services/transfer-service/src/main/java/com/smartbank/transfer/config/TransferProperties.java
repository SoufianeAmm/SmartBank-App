package com.smartbank.transfer.config;

import java.math.BigDecimal;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * Plafonds de virement, lus dans le Config Server (transfer-service.yml : smartbank.transfers.*).
 *
 * <p>{@code zone} : fuseau de la banque, qui définit le début de "la journée" pour le plafond
 * journalier. Fixé explicitement : dans Docker, le fuseau de la machine est UTC, ce qui ferait
 * repartir le plafond à 1 h du matin heure marocaine.</p>
 */
@Validated
@ConfigurationProperties(prefix = "smartbank.transfers")
public record TransferProperties(
        @NotNull @Positive BigDecimal maxAmountPerTransfer,
        @NotNull @Positive BigDecimal dailyLimit,
        @NotNull String currency,
        @NotNull String zone) {

    public TransferProperties {
        if (currency == null || currency.isBlank()) {
            currency = "MAD";
        }
        if (zone == null || zone.isBlank()) {
            zone = "Africa/Casablanca";
        }
    }
}
