package com.smartbank.transaction.config;
import org.apache.kafka.clients.admin.NewTopic; import org.springframework.context.annotation.Bean; import org.springframework.context.annotation.Configuration; import org.springframework.kafka.config.TopicBuilder; import com.smartbank.common.events.Topics;
@Configuration public class KafkaTopicsConfig { @Bean public NewTopic statementGeneratedTopic(){return TopicBuilder.name(Topics.STATEMENT_GENERATED).partitions(3).replicas(1).build();} }
