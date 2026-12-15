package com.smartbank.transfer.config;

import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.context.annotation.Configuration;

/**
 * Activation d'OpenFeign dans une classe dédiée (et non sur la classe principale)
 * pour que les tests @WebMvcTest ne tentent pas de créer les clients Feign.
 */
@Configuration
@EnableFeignClients(basePackages = "com.smartbank.transfer.client")
public class FeignConfig {
}
