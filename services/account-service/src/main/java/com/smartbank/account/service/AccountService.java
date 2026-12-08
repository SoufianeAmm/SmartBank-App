package com.smartbank.account.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.smartbank.account.client.CustomerLookupService;
import com.smartbank.account.domain.Account;
import com.smartbank.account.domain.AccountOperation;
import com.smartbank.account.domain.AccountOperationRepository;
import com.smartbank.account.domain.AccountRepository;
import com.smartbank.account.domain.AccountStatus;
import com.smartbank.account.domain.OperationType;
import com.smartbank.account.web.dto.AccountRequest;
import com.smartbank.account.web.dto.AccountResponse;
import com.smartbank.account.web.dto.OperationRequest;
import com.smartbank.account.web.dto.OperationResponse;
import com.smartbank.common.events.AccountCreatedEvent;
import com.smartbank.common.events.Topics;
import com.smartbank.common.web.BusinessException;
import com.smartbank.common.web.ResourceNotFoundException;

/**
 * Règles métier des comptes.
 * Le paramètre {@code staff} vaut true pour un AGENT/ADMIN : il peut voir et opérer sur tous les comptes.
 * Un CLIENT ne voit que ses propres comptes ; un compte d'un autre client est traité comme
 * introuvable (404) pour ne pas révéler l'existence d'un IBAN.
 */
@Service
@Transactional(readOnly = true)
public class AccountService {

    private static final int MAX_IBAN_ATTEMPTS = 5;

    private final AccountRepository accountRepository;
    private final AccountOperationRepository operationRepository;
    private final CustomerLookupService customerLookup;
    private final IbanGenerator ibanGenerator;
    private final KafkaTemplate<String, Object> kafkaTemplate;

    public AccountService(AccountRepository accountRepository, AccountOperationRepository operationRepository,
            CustomerLookupService customerLookup, IbanGenerator ibanGenerator,
            KafkaTemplate<String, Object> kafkaTemplate) {
        this.accountRepository = accountRepository;
        this.operationRepository = operationRepository;
        this.customerLookup = customerLookup;
        this.ibanGenerator = ibanGenerator;
        this.kafkaTemplate = kafkaTemplate;
    }

    // ------------------------------------------------------------------ création

    @Transactional
    public AccountResponse create(AccountRequest request) {
        // 404 si le client n'existe pas, 422 si customer-service est indisponible
        customerLookup.requireCustomer(request.customerId());

        Account account = new Account();
        account.setIban(newUniqueIban());
        account.setCustomerId(request.customerId());
        account.setType(request.type());
        Account saved = accountRepository.save(account);

        BigDecimal initialDeposit = request.initialDeposit();
        if (initialDeposit != null && initialDeposit.signum() > 0) {
            saved.credit(initialDeposit);
            operationRepository.save(new AccountOperation("OPEN-" + saved.getIban(), saved,
                    OperationType.CREDIT, initialDeposit, "Dépôt initial"));
        }

        // NB : en production on utiliserait le pattern "transactional outbox".
        kafkaTemplate.send(Topics.ACCOUNT_CREATED, String.valueOf(saved.getId()),
                new AccountCreatedEvent(saved.getId(), saved.getIban(), saved.getCustomerId(),
                        saved.getType().name(), Instant.now()));
        return AccountResponse.from(saved);
    }

    // ------------------------------------------------------------------ lecture

    public List<AccountResponse> findMine() {
        Long customerId = customerLookup.currentCustomer().id();
        return accountRepository.findByCustomerIdOrderByIdAsc(customerId).stream()
                .map(AccountResponse::from)
                .toList();
    }

    public Page<AccountResponse> findByCustomer(Long customerId, Pageable pageable) {
        return accountRepository.findByCustomerId(customerId, pageable).map(AccountResponse::from);
    }

    public AccountResponse findByIban(String iban, boolean staff) {
        Account account = get(iban);
        checkAccess(account, staff);
        return AccountResponse.from(account);
    }

    public Page<OperationResponse> findOperations(String iban, boolean staff, Pageable pageable) {
        Account account = get(iban);
        checkAccess(account, staff);
        return operationRepository.findByAccount(account, pageable).map(OperationResponse::from);
    }

    // ------------------------------------------------------------------ statut

    @Transactional
    public AccountResponse changeStatus(String iban, AccountStatus newStatus) {
        Account account = get(iban);
        if (account.getStatus() == AccountStatus.CLOSED) {
            throw new BusinessException("ACCOUNT_CLOSED", "Un compte clôturé ne peut plus changer de statut");
        }
        if (newStatus == AccountStatus.CLOSED && account.getBalance().signum() != 0) {
            throw new BusinessException("BALANCE_NOT_ZERO", "Le solde doit être nul pour clôturer le compte");
        }
        account.setStatus(newStatus);
        return AccountResponse.from(account);
    }

    // ------------------------------------------------------------------ débit / crédit

    @Transactional
    public OperationResponse debit(String iban, OperationRequest request, boolean staff) {
        return apply(iban, OperationType.DEBIT, request, staff);
    }

    @Transactional
    public OperationResponse credit(String iban, OperationRequest request) {
        // Le crédit n'exige pas d'être propriétaire : c'est le compte bénéficiaire d'un virement.
        return apply(iban, OperationType.CREDIT, request, true);
    }

    /**
     * Idempotence : si operationId a déjà été traité, on renvoie le résultat enregistré
     * sans toucher au solde. Le même operationId avec des paramètres différents est refusé (409).
     */
    private OperationResponse apply(String rawIban, OperationType type, OperationRequest request, boolean staff) {
        String iban = normalize(rawIban);

        var existing = operationRepository.findByOperationId(request.operationId());
        if (existing.isPresent()) {
            AccountOperation op = existing.get();
            boolean sameRequest = op.getAccount().getIban().equals(iban)
                    && op.getType() == type
                    && op.getAmount().compareTo(request.amount()) == 0;
            if (!sameRequest) {
                throw new BusinessException("OPERATION_ID_CONFLICT",
                        "Cet operationId a déjà été utilisé pour une autre opération", HttpStatus.CONFLICT);
            }
            if (type == OperationType.DEBIT) {
                checkAccess(op.getAccount(), staff);
            }
            return OperationResponse.from(op);
        }

        Account account = get(iban);
        if (type == OperationType.DEBIT) {
            checkAccess(account, staff);
        }
        if (!account.isActive()) {
            throw new BusinessException("ACCOUNT_NOT_ACTIVE", "Le compte " + iban + " n'est pas actif");
        }
        if (type == OperationType.DEBIT) {
            if (!account.hasSufficientBalance(request.amount())) {
                throw new BusinessException("INSUFFICIENT_FUNDS", "Solde insuffisant");
            }
            account.debit(request.amount());
        } else {
            account.credit(request.amount());
        }
        // Le @Version du compte est vérifié au commit : une modification concurrente -> 409.
        AccountOperation saved = operationRepository.save(
                new AccountOperation(request.operationId(), account, type, request.amount(), request.reference()));
        return OperationResponse.from(saved);
    }

    // ------------------------------------------------------------------ utilitaires

    private Account get(String iban) {
        String normalized = normalize(iban);
        return accountRepository.findByIban(normalized)
                .orElseThrow(() -> new ResourceNotFoundException("Compte", normalized));
    }

    private void checkAccess(Account account, boolean staff) {
        if (staff) {
            return;
        }
        Long currentCustomerId = customerLookup.currentCustomer().id();
        if (!account.getCustomerId().equals(currentCustomerId)) {
            throw new ResourceNotFoundException("Compte", account.getIban());
        }
    }

    private String newUniqueIban() {
        for (int i = 0; i < MAX_IBAN_ATTEMPTS; i++) {
            String iban = ibanGenerator.generate();
            if (!accountRepository.existsByIban(iban)) {
                return iban;
            }
        }
        throw new IllegalStateException("Impossible de générer un IBAN unique");
    }

    private static String normalize(String iban) {
        return IbanGenerator.normalize(iban);
    }
}
