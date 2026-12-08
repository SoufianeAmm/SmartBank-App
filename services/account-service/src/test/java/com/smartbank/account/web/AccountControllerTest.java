package com.smartbank.account.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.smartbank.account.domain.Account;
import com.smartbank.account.domain.AccountStatus;
import com.smartbank.account.domain.AccountType;
import com.smartbank.account.domain.OperationType;
import com.smartbank.account.service.AccountService;
import com.smartbank.account.web.dto.AccountResponse;
import com.smartbank.account.web.dto.OperationResponse;
import com.smartbank.common.security.SmartbankSecurityAutoConfiguration;
import com.smartbank.common.web.BusinessException;
import com.smartbank.common.web.SmartbankWebAutoConfiguration;

@WebMvcTest(AccountController.class)
@ImportAutoConfiguration({SmartbankSecurityAutoConfiguration.class, SmartbankWebAutoConfiguration.class})
class AccountControllerTest {

    private static final String IBAN = "MA640000000000000000000001";

    @Autowired
    MockMvc mvc;

    @MockitoBean
    AccountService service;

    @MockitoBean
    JwtDecoder jwtDecoder;

    private static final String CREATE_BODY = """
            {"customerId":7,"type":"CURRENT","initialDeposit":100.00}
            """;

    private static final String DEBIT_BODY = """
            {"operationId":"op-1","amount":50.00,"reference":"virement"}
            """;

    @Test
    void anonymousRequestIsRejected() throws Exception {
        mvc.perform(get("/api/accounts/me")).andExpect(status().isUnauthorized());
    }

    @Test
    void clientCannotOpenAccount() throws Exception {
        mvc.perform(post("/api/accounts")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_CLIENT")))
                        .contentType(MediaType.APPLICATION_JSON).content(CREATE_BODY))
                .andExpect(status().isForbidden());
    }

    @Test
    void agentCanOpenAccount() throws Exception {
        when(service.create(any())).thenReturn(new AccountResponse(1L, IBAN, 7L, AccountType.CURRENT,
                AccountStatus.ACTIVE, new BigDecimal("100.00"), Account.DEFAULT_CURRENCY, Instant.now()));

        mvc.perform(post("/api/accounts")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_AGENT")))
                        .contentType(MediaType.APPLICATION_JSON).content(CREATE_BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.iban").value(IBAN))
                .andExpect(jsonPath("$.currency").value("MAD"));
    }

    @Test
    void debitWithInvalidPayloadReturnsProblemDetail() throws Exception {
        mvc.perform(post("/api/accounts/{iban}/debit", IBAN)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_CLIENT")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"operationId\":\"\",\"amount\":-5}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors.amount").exists())
                .andExpect(jsonPath("$.errors.operationId").exists());
    }

    @Test
    void debitByClientIsNotTreatedAsStaff() throws Exception {
        when(service.debit(eq(IBAN), any(), eq(false))).thenReturn(new OperationResponse("op-1", IBAN,
                OperationType.DEBIT, new BigDecimal("50.00"), new BigDecimal("50.00"), "virement", Instant.now()));

        mvc.perform(post("/api/accounts/{iban}/debit", IBAN)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_CLIENT")))
                        .contentType(MediaType.APPLICATION_JSON).content(DEBIT_BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balanceAfter").value(50.00));
    }

    @Test
    void insufficientFundsReturns422() throws Exception {
        when(service.debit(eq(IBAN), any(), anyBoolean()))
                .thenThrow(new BusinessException("INSUFFICIENT_FUNDS", "Solde insuffisant"));

        mvc.perform(post("/api/accounts/{iban}/debit", IBAN)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_CLIENT")))
                        .contentType(MediaType.APPLICATION_JSON).content(DEBIT_BODY))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_FUNDS"));
    }

    @Test
    void concurrentUpdateReturns409() throws Exception {
        when(service.debit(eq(IBAN), any(), anyBoolean()))
                .thenThrow(new ObjectOptimisticLockingFailureException(Account.class, 1L));

        mvc.perform(post("/api/accounts/{iban}/debit", IBAN)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_AGENT")))
                        .contentType(MediaType.APPLICATION_JSON).content(DEBIT_BODY))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONCURRENT_UPDATE"));
    }
}
