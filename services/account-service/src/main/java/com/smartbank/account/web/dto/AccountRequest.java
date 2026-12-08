package com.smartbank.account.web.dto;

import java.math.BigDecimal;

import com.smartbank.account.domain.AccountType;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

public record AccountRequest(
        @NotNull @Positive Long customerId,
        @NotNull AccountType type,
        /** Optionnel : dépôt initial en MAD (0 par défaut). */
        @PositiveOrZero @Digits(integer = 15, fraction = 2, message = "2 décimales maximum") BigDecimal initialDeposit) {
}
