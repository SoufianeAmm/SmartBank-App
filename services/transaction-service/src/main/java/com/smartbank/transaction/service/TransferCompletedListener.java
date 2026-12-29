package com.smartbank.transaction.service;
import java.time.Instant;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import com.smartbank.common.events.Topics;
import com.smartbank.common.events.TransferCompletedEvent;
import com.smartbank.transaction.domain.Transaction;
import com.smartbank.transaction.domain.TransactionRepository;
@Component
public class TransferCompletedListener {
    private final TransactionRepository repository;
    public TransferCompletedListener(TransactionRepository repository){this.repository=repository;}
    @KafkaListener(topics=Topics.TRANSFER_COMPLETED)
    @Transactional
    public void onTransferCompleted(TransferCompletedEvent event){
        Instant at=event.occurredAt()==null?Instant.now():event.occurredAt();
        if(!repository.existsByTransferIdAndIban(event.transferId(),event.sourceIban())) repository.save(new Transaction(event.transferId(),event.sourceIban(),"DEBIT",event.amount(),event.currency(),event.label(),at));
        if(!repository.existsByTransferIdAndIban(event.transferId(),event.targetIban())) repository.save(new Transaction(event.transferId(),event.targetIban(),"CREDIT",event.amount(),event.currency(),event.label(),at));
    }
}
