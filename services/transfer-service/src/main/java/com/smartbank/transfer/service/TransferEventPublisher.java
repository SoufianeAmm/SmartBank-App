package com.smartbank.transfer.service;

import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import com.smartbank.common.events.Topics;
import com.smartbank.common.events.TransferCompletedEvent;
import com.smartbank.common.events.TransferFailedEvent;
import com.smartbank.transfer.domain.Transfer;

/**
 * Publie les événements de fin de virement. Clé Kafka = IBAN source : tous les événements
 * d'un même compte vont dans la même partition, donc sont consommés dans l'ordre.
 * Un échec d'envoi est journalisé mais n'annule pas le virement (l'argent a déjà bougé).
 */
@Component
public class TransferEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(TransferEventPublisher.class);

    private final KafkaTemplate<String, Object> kafkaTemplate;

    public TransferEventPublisher(KafkaTemplate<String, Object> kafkaTemplate) {
        this.kafkaTemplate = kafkaTemplate;
    }

    public void completed(Transfer t) {
        send(Topics.TRANSFER_COMPLETED, t, new TransferCompletedEvent(t.getId(), t.getSourceIban(), t.getTargetIban(),
                t.getAmount(), t.getCurrency(), t.getLabel(), Instant.now()));
    }

    public void failed(Transfer t) {
        send(Topics.TRANSFER_FAILED, t, new TransferFailedEvent(t.getId(), t.getSourceIban(), t.getTargetIban(),
                t.getAmount(), t.getFailureReason(), Instant.now()));
    }

    private void send(String topic, Transfer t, Object event) {
        try {
            kafkaTemplate.send(topic, t.getSourceIban(), event).whenComplete((result, ex) -> {
                if (ex != null) {
                    log.error("Événement {} non publié pour le virement {} : {}", topic, t.getId(), ex.toString());
                }
            });
        } catch (RuntimeException e) {
            log.error("Événement {} non publié pour le virement {} : {}", topic, t.getId(), e.toString());
        }
    }
}
