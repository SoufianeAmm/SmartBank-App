package com.smartbank.transfer.client;

import org.springframework.context.annotation.Bean;

import com.fasterxml.jackson.databind.ObjectMapper;

import feign.codec.ErrorDecoder;

/**
 * Configuration propre au client AccountClient.
 * Volontairement SANS @Configuration : sinon elle s'appliquerait à tous les clients Feign.
 */
public class AccountClientConfig {

    @Bean
    public ErrorDecoder accountErrorDecoder(ObjectMapper objectMapper) {
        return new AccountErrorDecoder(objectMapper);
    }
}
