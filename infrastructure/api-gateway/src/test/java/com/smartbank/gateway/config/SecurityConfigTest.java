package com.smartbank.gateway.config;

import static org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.mockJwt;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.WebFluxTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.reactive.server.WebTestClient;

import com.smartbank.gateway.web.FallbackController;

/**
 * Règles d'accès de la gateway. Les routes vers les microservices ne sont pas chargées
 * dans ce test : une requête autorisée aboutit donc à un 404, une requête bloquée à un 401 / 403.
 */
@WebFluxTest(controllers = FallbackController.class)
@Import(SecurityConfig.class)
class SecurityConfigTest {

    private static final String IBAN = "MA649997800000000000000000001";
    private static final String BODY = "{\"operationId\":\"op-1\",\"amount\":10}";

    @Autowired
    WebTestClient client;

    @MockitoBean
    ReactiveJwtDecoder jwtDecoder;

    @Test
    void debitIsRefusedEvenWithAValidToken() {
        client.mutateWith(mockJwt())
                .post().uri("/api/accounts/{iban}/debit", IBAN)
                .contentType(MediaType.APPLICATION_JSON).bodyValue(BODY)
                .exchange()
                .expectStatus().isForbidden();
    }

    @Test
    void creditIsRefusedEvenWithAValidToken() {
        client.mutateWith(mockJwt())
                .post().uri("/api/accounts/{iban}/credit", IBAN)
                .contentType(MediaType.APPLICATION_JSON).bodyValue(BODY)
                .exchange()
                .expectStatus().isForbidden();
    }

    @Test
    void debitWithoutTokenIsUnauthorized() {
        client.post().uri("/api/accounts/{iban}/debit", IBAN)
                .contentType(MediaType.APPLICATION_JSON).bodyValue(BODY)
                .exchange()
                .expectStatus().isUnauthorized();
    }

    @Test
    void otherAccountEndpointsStillPassThrough() {
        client.mutateWith(mockJwt())
                .get().uri("/api/accounts/me")
                .exchange()
                .expectStatus().isNotFound(); // autorisé par la gateway (pas de route dans ce test)

        client.mutateWith(mockJwt())
                .get().uri("/api/accounts/{iban}/operations", IBAN)
                .exchange()
                .expectStatus().isNotFound();
    }

    @Test
    void anonymousRequestToTheApiIsUnauthorized() {
        client.get().uri("/api/accounts/me").exchange().expectStatus().isUnauthorized();
    }

    @Test
    void fallbackStaysPublic() {
        // Accessible sans token : la réponse vient du FallbackController (503 + ProblemDetail),
        // et non du filtre de sécurité (qui renverrait 401).
        client.get().uri("/fallback/account-service")
                .exchange()
                .expectStatus().isEqualTo(503)
                .expectBody().jsonPath("$.code").isEqualTo("SERVICE_UNAVAILABLE");
    }
}
