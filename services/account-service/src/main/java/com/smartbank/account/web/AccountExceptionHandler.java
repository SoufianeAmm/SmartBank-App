package com.smartbank.account.web;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Erreurs de concurrence propres à account-service, au même format ProblemDetail
 * que le GlobalExceptionHandler commun. L'appelant peut rejouer la requête avec
 * le même operationId sans risque de double débit.
 */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public class AccountExceptionHandler {

    @ExceptionHandler(OptimisticLockingFailureException.class)
    public ProblemDetail handleOptimisticLock(OptimisticLockingFailureException ex) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,
                "Le compte a été modifié en parallèle, réessayez");
        pd.setProperty("code", "CONCURRENT_UPDATE");
        return pd;
    }

    /** Deux requêtes simultanées avec le même operationId : la contrainte d'unicité a tranché. */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ProblemDetail handleDuplicate(DataIntegrityViolationException ex) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,
                "Opération déjà en cours de traitement, réessayez");
        pd.setProperty("code", "DUPLICATE_OPERATION");
        return pd;
    }
}
