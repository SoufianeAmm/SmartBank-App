package com.smartbank.gateway.config;

import java.time.Duration;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.web.server.SecurityWebFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.reactive.CorsConfigurationSource;
import org.springframework.web.cors.reactive.UrlBasedCorsConfigurationSource;

/**
 * Contrôle d'accès à l'entrée du système : toute requête /api/** doit porter
 * un JWT Keycloak valide. Les contrôles fins par rôle (CLIENT/AGENT/ADMIN)
 * sont faits dans chaque microservice avec @PreAuthorize.
 *
 * Les endpoints internes de débit / crédit d'account-service sont refusés ici (403) :
 * seul transfer-service doit les appeler, et il le fait directement via Eureka,
 * sans passer par la gateway. Sans ce blocage, un client connecté pourrait
 * créditer n'importe quel compte depuis son navigateur.
 */
@Configuration
@EnableWebFluxSecurity
public class SecurityConfig {

    /** Endpoints réservés aux appels entre microservices, jamais exposés à l'extérieur. */
    static final String[] INTERNAL_ENDPOINTS = {"/api/accounts/*/debit", "/api/accounts/*/credit"};

    @Bean
    public SecurityWebFilterChain securityWebFilterChain(ServerHttpSecurity http) {
        return http
                .csrf(ServerHttpSecurity.CsrfSpec::disable)
                .cors(Customizer.withDefaults())
                .authorizeExchange(ex -> ex
                        .pathMatchers(HttpMethod.OPTIONS).permitAll()
                        .pathMatchers("/actuator/**", "/fallback/**").permitAll()
                        .pathMatchers(INTERNAL_ENDPOINTS).denyAll()
                        .anyExchange().authenticated())
                .oauth2ResourceServer(oauth2 -> oauth2.jwt(Customizer.withDefaults()))
                .build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource(
            @Value("${smartbank.cors.allowed-origins}") List<String> allowedOrigins) {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(allowedOrigins);
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("*"));
        config.setExposedHeaders(List.of("Location", "Content-Disposition"));
        config.setMaxAge(Duration.ofHours(1));
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }
}
