package com.smartbank.account.domain;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AccountRepository extends JpaRepository<Account, Long> {

    Optional<Account> findByIban(String iban);

    boolean existsByIban(String iban);

    List<Account> findByCustomerIdOrderByIdAsc(Long customerId);

    Page<Account> findByCustomerId(Long customerId, Pageable pageable);
}
