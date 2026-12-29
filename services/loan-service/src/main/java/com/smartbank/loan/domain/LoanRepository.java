package com.smartbank.loan.domain;
import org.springframework.data.domain.Page; import org.springframework.data.domain.Pageable; import org.springframework.data.jpa.repository.JpaRepository;
public interface LoanRepository extends JpaRepository<LoanRequest,Long>{ Page<LoanRequest> findByCustomerId(Long customerId,Pageable pageable); }
