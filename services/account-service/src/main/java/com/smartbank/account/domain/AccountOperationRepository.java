package com.smartbank.account.domain;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AccountOperationRepository extends JpaRepository<AccountOperation, Long> {

    Optional<AccountOperation> findByOperationId(String operationId);

    Page<AccountOperation> findByAccount(Account account, Pageable pageable);
}
