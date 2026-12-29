package com.smartbank.loan.config;
import org.apache.kafka.clients.admin.NewTopic; import org.springframework.context.annotation.Bean; import org.springframework.context.annotation.Configuration; import org.springframework.kafka.config.TopicBuilder; import com.smartbank.common.events.Topics;
@Configuration public class KafkaTopicsConfig { @Bean public NewTopic loanDecidedTopic(){return TopicBuilder.name(Topics.LOAN_DECIDED).partitions(3).replicas(1).build();} }
