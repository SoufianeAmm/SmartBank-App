package com.smartbank.notification.config;

import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.context.annotation.Configuration;

/** Active les clients Feign du service (résolution par Eureka + propagation du JWT). */
@Configuration
@EnableFeignClients(basePackages = "com.smartbank.notification.client")
public class FeignConfig {
}
