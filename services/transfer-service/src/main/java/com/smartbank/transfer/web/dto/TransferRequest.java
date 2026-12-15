package com.smartbank.transfer.web.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record TransferRequest(
        @NotBlank @Pattern(regexp = "^\\s*[A-Za-z]{2}[0-9 ]{10,40}\\s*$", message = "IBAN invalide")
        String sourceIban,
        @NotBlank @Pattern(regexp = "^\\s*[A-Za-z]{2}[0-9 ]{10,40}\\s*$", message = "IBAN invalide")
        String targetIban,
        @NotNull @Positive @Digits(integer = 15, fraction = 2, message = "2 décimales maximum")
        BigDecimal amount,
        @Size(max = 140) String label) {
}
