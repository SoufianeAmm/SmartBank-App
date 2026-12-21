package com.smartbank.transfer.client;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;

import feign.FeignException;
import feign.Request;
import feign.Response;

class AccountErrorDecoderTest {

    private final AccountErrorDecoder decoder = new AccountErrorDecoder(new ObjectMapper());

    private static Response response(int status, String body) {
        Request request = Request.create(Request.HttpMethod.POST, "http://account-service/api/accounts/X/debit",
                Map.of(), null, StandardCharsets.UTF_8, null);
        Response.Builder builder = Response.builder().status(status).reason("x").request(request).headers(Map.of());
        if (body != null) {
            builder.body(body, StandardCharsets.UTF_8);
        }
        return builder.build();
    }

    @Test
    void insufficientFunds_isABusinessRejection_withUpstreamCodeAndDetail() {
        Exception e = decoder.decode("debit", response(422,
                "{\"status\":422,\"detail\":\"Solde insuffisant\",\"code\":\"INSUFFICIENT_FUNDS\"}"));

        assertThat(e).isInstanceOf(AccountRejectedException.class).hasMessage("Solde insuffisant");
        assertThat(((AccountRejectedException) e).getCode()).isEqualTo("INSUFFICIENT_FUNDS");
    }

    @Test
    void concurrentUpdate_isTemporary_soItGetsRetried() {
        Exception e = decoder.decode("debit", response(409,
                "{\"status\":409,\"detail\":\"Le compte a été modifié en parallèle\",\"code\":\"CONCURRENT_UPDATE\"}"));

        assertThat(e).isInstanceOf(AccountTemporaryException.class);
    }

    @Test
    void operationIdConflict_isNotRetried() {
        Exception e = decoder.decode("debit", response(409,
                "{\"status\":409,\"detail\":\"Cet operationId a déjà été utilisé\",\"code\":\"OPERATION_ID_CONFLICT\"}"));

        assertThat(e).isInstanceOf(AccountRejectedException.class);
    }

    @Test
    void notFoundWithoutBody_getsADefaultCode() {
        Exception e = decoder.decode("credit", response(404, null));

        assertThat(e).isInstanceOf(AccountRejectedException.class);
        assertThat(((AccountRejectedException) e).getCode()).isEqualTo("ACCOUNT_NOT_FOUND");
    }

    @Test
    void httpStatusIsKept_toTellAForeignOrUnknownAccountFromABusinessRefusal() {
        var notFound = (AccountRejectedException) decoder.decode("debit", response(404,
                "{\"status\":404,\"detail\":\"Compte introuvable\",\"code\":\"NOT_FOUND\"}"));
        var refused = (AccountRejectedException) decoder.decode("debit", response(422,
                "{\"status\":422,\"detail\":\"Solde insuffisant\",\"code\":\"INSUFFICIENT_FUNDS\"}"));

        assertThat(notFound.isAccountInaccessible()).isTrue();
        assertThat(refused.isAccountInaccessible()).isFalse();
    }

    @Test
    void serverError_staysATechnicalFeignException() {
        Exception e = decoder.decode("debit", response(503, "Service Unavailable"));

        assertThat(e).isInstanceOf(FeignException.class).isNotInstanceOf(AccountRejectedException.class);
    }
}
