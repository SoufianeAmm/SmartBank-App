package com.smartbank.account.web.dto;

import com.smartbank.account.domain.AccountStatus;

import jakarta.validation.constraints.NotNull;

public record StatusRequest(@NotNull AccountStatus status) {
}
