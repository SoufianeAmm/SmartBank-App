package com.smartbank.transfer.client;

import java.io.IOException;
import java.io.InputStream;
import java.util.Set;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import feign.Response;
import feign.codec.ErrorDecoder;

/**
 * Traduit les erreurs HTTP d'account-service (format ProblemDetail : status, detail, code)
 * en exceptions qui disent à la saga quoi faire :
 * <ul>
 *   <li>409 CONCURRENT_UPDATE / DUPLICATE_OPERATION → {@link AccountTemporaryException} : on réessaie ;</li>
 *   <li>autre 4xx → {@link AccountRejectedException} : refus métier, pas de nouvel essai ;</li>
 *   <li>5xx → erreur Feign standard : panne technique, réessayée puis comptée par le circuit breaker.</li>
 * </ul>
 */
public class AccountErrorDecoder implements ErrorDecoder {

    private static final Set<String> RETRYABLE_CODES = Set.of("CONCURRENT_UPDATE", "DUPLICATE_OPERATION");

    private final ObjectMapper objectMapper;
    private final ErrorDecoder defaultDecoder = new ErrorDecoder.Default();

    public AccountErrorDecoder(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public Exception decode(String methodKey, Response response) {
        int status = response.status();
        if (status < 400 || status >= 500) {
            return defaultDecoder.decode(methodKey, response);
        }
        JsonNode body = readBody(response);
        String code = text(body, "code", defaultCode(status));
        String detail = text(body, "detail", "Opération refusée par account-service (HTTP " + status + ")");

        if (status == 409 && RETRYABLE_CODES.contains(code)) {
            return new AccountTemporaryException(code, detail);
        }
        return new AccountRejectedException(code, detail, status);
    }

    private JsonNode readBody(Response response) {
        if (response.body() == null) {
            return null;
        }
        try (InputStream in = response.body().asInputStream()) {
            return objectMapper.readTree(in);
        } catch (IOException e) {
            return null;
        }
    }

    private static String text(JsonNode body, String field, String fallback) {
        if (body == null || !body.hasNonNull(field)) {
            return fallback;
        }
        String value = body.get(field).asText();
        return value.isBlank() ? fallback : value;
    }

    private static String defaultCode(int status) {
        return switch (status) {
            case 401 -> "UNAUTHORIZED";
            case 403 -> "FORBIDDEN";
            case 404 -> "ACCOUNT_NOT_FOUND";
            default -> "ACCOUNT_OPERATION_REJECTED";
        };
    }
}
