package com.smartbank.transfer.config;

import java.time.Clock;
import java.time.ZoneId;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Horloge injectable, dans le fuseau de la banque (smartbank.transfers.zone) et non celui de
 * la machine. Les tests peuvent fixer "aujourd'hui" pour le plafond journalier.
 */
@Configuration
public class ClockConfig {

    @Bean
    public Clock clock(TransferProperties properties) {
        return Clock.system(ZoneId.of(properties.zone()));
    }
}
