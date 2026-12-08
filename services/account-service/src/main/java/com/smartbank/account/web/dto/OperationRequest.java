package com.smartbank.account.web.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * Débit ou crédit d'un compte (appel interne, ex. transfer-service).
 * operationId : identifiant unique fourni par l'appelant ; rejouer la même requête
 * avec le même operationId renvoie le même résultat sans re-modifier le solde.
 */
public record OperationRequest(
        @NotBlank @Size(max = 64) String operationId,
        @NotNull @Positive @Digits(integer = 15, fraction = 2, message = "2 décimales maximum") BigDecimal amount,
        @Size(max = 140) String reference) {
}
