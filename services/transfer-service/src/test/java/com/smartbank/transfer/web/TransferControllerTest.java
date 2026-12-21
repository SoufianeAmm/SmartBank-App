package com.smartbank.transfer.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.smartbank.common.security.SmartbankSecurityAutoConfiguration;
import com.smartbank.common.web.SmartbankWebAutoConfiguration;
import com.smartbank.transfer.domain.Transfer;
import com.smartbank.transfer.service.TransferService;

@WebMvcTest(TransferController.class)
@ImportAutoConfiguration({SmartbankSecurityAutoConfiguration.class, SmartbankWebAutoConfiguration.class})
class TransferControllerTest {

    private static final String BODY = """
            {"sourceIban":"MA640000000000000000000001","targetIban":"MA640000000000000000000002",
             "amount":250.00,"label":"Loyer"}
            """;

    @Autowired
    MockMvc mvc;

    @MockitoBean
    TransferService service;

    @MockitoBean
    JwtDecoder jwtDecoder;

    private static Transfer transfer() {
        return new Transfer("key-1", "user-1", "MA640000000000000000000001", "MA640000000000000000000002",
                new BigDecimal("250.00"), "MAD", "Loyer");
    }

    @Test
    void anonymous_isRejected() throws Exception {
        mvc.perform(post("/api/transfers").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void missingIdempotencyKey_returns400() throws Exception {
        mvc.perform(post("/api/transfers").with(jwt().jwt(j -> j.subject("user-1")))
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isBadRequest());
    }

    @Test
    void invalidBody_returnsValidationProblemDetail() throws Exception {
        mvc.perform(post("/api/transfers").with(jwt().jwt(j -> j.subject("user-1")))
                        .header("Idempotency-Key", "key-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sourceIban\":\"nope\",\"targetIban\":\"\",\"amount\":-5}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors.amount").exists());
    }

    @Test
    void completedTransfer_returns201() throws Exception {
        Transfer t = transfer();
        t.markDebited();
        t.markCompleted();
        when(service.initiate(any(), eq("key-1"), eq("user-1"))).thenReturn(t);

        mvc.perform(post("/api/transfers").with(jwt().jwt(j -> j.subject("user-1")))
                        .header("Idempotency-Key", "key-1")
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/transfers/" + t.getId()))
                .andExpect(jsonPath("$.status").value("COMPLETED"));
    }

    @Test
    void refusedTransfer_returns422ProblemDetail_withCodeAndTransferId() throws Exception {
        Transfer t = transfer();
        t.markFailed("INSUFFICIENT_FUNDS", "Solde insuffisant");
        when(service.initiate(any(), any(), any())).thenReturn(t);

        mvc.perform(post("/api/transfers").with(jwt().jwt(j -> j.subject("user-1")))
                        .header("Idempotency-Key", "key-1")
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_FUNDS"))
                .andExpect(jsonPath("$.detail").value("Solde insuffisant"))
                .andExpect(jsonPath("$.transferId").value(t.getId()))
                .andExpect(jsonPath("$.status").value(422))
                .andExpect(jsonPath("$.transferStatus").value("FAILED"));
    }

    @Test
    void interruptedTransfer_returns202() throws Exception {
        Transfer t = transfer();
        t.markDebited();
        when(service.initiate(any(), any(), any())).thenReturn(t);

        mvc.perform(post("/api/transfers").with(jwt().jwt(j -> j.subject("user-1")))
                        .header("Idempotency-Key", "key-1")
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("DEBITED"));
    }

    @Test
    void client_cannotListAllTransfers() throws Exception {
        mvc.perform(get("/api/transfers").with(jwt().authorities(new SimpleGrantedAuthority("ROLE_CLIENT"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void client_cannotResumeTransfers() throws Exception {
        mvc.perform(post("/api/transfers/abc/resume")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_CLIENT"))))
                .andExpect(status().isForbidden());
    }
}
