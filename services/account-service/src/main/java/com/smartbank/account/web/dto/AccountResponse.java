package com.smartbank.account.web.dto;

import java.math.BigDecimal;
import java.time.Instant;

import com.smartbank.account.domain.Account;
import com.smartbank.account.domain.AccountStatus;
import com.smartbank.account.domain.AccountType;

public record AccountResponse(
        Long id,
        String iban,
        Long customerId,
        AccountType type,
        AccountStatus status,
        BigDecimal balance,
        String currency,
        Instant createdAt) {

    public static AccountResponse from(Account a) {
        return new AccountResponse(a.getId(), a.getIban(), a.getCustomerId(), a.getType(), a.getStatus(),
                a.getBalance(), a.getCurrency(), a.getCreatedAt());
    }
}
