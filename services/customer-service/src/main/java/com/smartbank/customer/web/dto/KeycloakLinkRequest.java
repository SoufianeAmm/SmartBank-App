package com.smartbank.customer.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** keycloakUserId = "sub" de l'utilisateur Keycloak (visible dans la console Keycloak). */
public record KeycloakLinkRequest(@NotBlank @Size(max = 64) String keycloakUserId) {
}
