package com.smartbank.transfer.web;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Deux requêtes simultanées avec la même Idempotency-Key : la contrainte d'unicité
 * (initiator_id, idempotency_key) n'en laisse passer qu'une. L'autre reçoit 409 et peut
 * rejouer la requête pour obtenir le résultat du virement déjà créé.
 */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public class TransferExceptionHandler {

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ProblemDetail handleDuplicate(DataIntegrityViolationException ex) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,
                "Ce virement est déjà en cours de traitement, réessayez dans un instant");
        pd.setProperty("code", "DUPLICATE_REQUEST");
        return pd;
    }
}
