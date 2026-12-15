package com.smartbank.transfer.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

import com.smartbank.common.events.Topics;

/** Topics PRODUITS par transfer-service. */
@Configuration
public class KafkaTopicsConfig {

    @Bean
    public NewTopic transferCompletedTopic() {
        return TopicBuilder.name(Topics.TRANSFER_COMPLETED).partitions(3).replicas(1).build();
    }

    @Bean
    public NewTopic transferFailedTopic() {
        return TopicBuilder.name(Topics.TRANSFER_FAILED).partitions(3).replicas(1).build();
    }
}
