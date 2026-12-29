package com.smartbank.transaction.domain;
import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
public interface TransactionRepository extends JpaRepository<Transaction, Long> {
    boolean existsByTransferIdAndIban(String transferId, String iban);
    List<Transaction> findByIbanAndOccurredAtGreaterThanEqualAndOccurredAtLessThanOrderByOccurredAtDesc(String iban, Instant from, Instant to);
    List<Transaction> findByOccurredAtGreaterThanEqualAndOccurredAtLessThanOrderByIbanAscOccurredAtAsc(Instant from, Instant to);
}
