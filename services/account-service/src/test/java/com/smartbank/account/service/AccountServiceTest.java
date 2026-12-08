package com.smartbank.account.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.kafka.core.KafkaTemplate;

import com.smartbank.account.client.CustomerClient.CustomerSummary;
import com.smartbank.account.client.CustomerLookupService;
import com.smartbank.account.domain.Account;
import com.smartbank.account.domain.AccountOperation;
import com.smartbank.account.domain.AccountOperationRepository;
import com.smartbank.account.domain.AccountRepository;
import com.smartbank.account.domain.AccountStatus;
import com.smartbank.account.domain.AccountType;
import com.smartbank.account.domain.OperationType;
import com.smartbank.account.web.dto.AccountRequest;
import com.smartbank.account.web.dto.AccountResponse;
import com.smartbank.account.web.dto.OperationRequest;
import com.smartbank.account.web.dto.OperationResponse;
import com.smartbank.common.events.AccountCreatedEvent;
import com.smartbank.common.events.Topics;
import com.smartbank.common.web.BusinessException;
import com.smartbank.common.web.ResourceNotFoundException;

@ExtendWith(MockitoExtension.class)
class AccountServiceTest {

    private static final String IBAN = "MA640000000000000000000001";

    @Mock
    AccountRepository accountRepository;

    @Mock
    AccountOperationRepository operationRepository;

    @Mock
    CustomerLookupService customerLookup;

    @Mock
    IbanGenerator ibanGenerator;

    @Mock
    KafkaTemplate<String, Object> kafkaTemplate;

    @InjectMocks
    AccountService service;

    private static Account account(Long customerId, String balance) {
        Account a = new Account();
        a.setId(1L);
        a.setIban(IBAN);
        a.setCustomerId(customerId);
        a.setType(AccountType.CURRENT);
        a.setBalance(new BigDecimal(balance));
        return a;
    }

    private static OperationRequest op(String id, String amount) {
        return new OperationRequest(id, new BigDecimal(amount), "test");
    }

    // ------------------------------------------------------------------ création

    @Test
    void create_opensAccountWithInitialDepositAndPublishesEvent() {
        when(customerLookup.requireCustomer(7L)).thenReturn(new CustomerSummary(7L, "Sara", "Alaoui", "s@mail.com"));
        when(ibanGenerator.generate()).thenReturn(IBAN);
        when(accountRepository.existsByIban(IBAN)).thenReturn(false);
        when(accountRepository.save(any(Account.class))).thenAnswer(inv -> {
            Account a = inv.getArgument(0);
            a.setId(42L);
            return a;
        });

        AccountResponse response = service.create(
                new AccountRequest(7L, AccountType.SAVINGS, new BigDecimal("500.00")));

        assertThat(response.id()).isEqualTo(42L);
        assertThat(response.iban()).isEqualTo(IBAN);
        assertThat(response.balance()).isEqualByComparingTo("500.00");
        assertThat(response.status()).isEqualTo(AccountStatus.ACTIVE);
        assertThat(response.currency()).isEqualTo("MAD");
        verify(operationRepository).save(any(AccountOperation.class));
        verify(kafkaTemplate).send(eq(Topics.ACCOUNT_CREATED), eq("42"), any(AccountCreatedEvent.class));
    }

    @Test
    void create_withoutDepositStartsAtZero() {
        when(ibanGenerator.generate()).thenReturn(IBAN);
        when(accountRepository.save(any(Account.class))).thenAnswer(inv -> inv.getArgument(0));

        AccountResponse response = service.create(new AccountRequest(7L, AccountType.CURRENT, null));

        assertThat(response.balance()).isEqualByComparingTo("0");
        verify(operationRepository, never()).save(any());
    }

    @Test
    void create_rejectsUnknownCustomer() {
        when(customerLookup.requireCustomer(99L)).thenThrow(new ResourceNotFoundException("Client", 99L));

        assertThatThrownBy(() -> service.create(new AccountRequest(99L, AccountType.CURRENT, null)))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(accountRepository, never()).save(any());
        verify(kafkaTemplate, never()).send(anyString(), anyString(), any());
    }

    // ------------------------------------------------------------------ lecture

    @Test
    void findMine_returnsAccountsOfConnectedCustomer() {
        when(customerLookup.currentCustomer()).thenReturn(new CustomerSummary(7L, "Sara", "Alaoui", "s@mail.com"));
        when(accountRepository.findByCustomerIdOrderByIdAsc(7L)).thenReturn(List.of(account(7L, "10.00")));

        assertThat(service.findMine()).extracting(AccountResponse::iban).containsExactly(IBAN);
    }

    @Test
    void findByIban_hidesAccountOfAnotherCustomer() {
        when(accountRepository.findByIban(IBAN)).thenReturn(Optional.of(account(8L, "10.00")));
        when(customerLookup.currentCustomer()).thenReturn(new CustomerSummary(7L, "Sara", "Alaoui", "s@mail.com"));

        assertThatThrownBy(() -> service.findByIban(IBAN, false)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void findByIban_staffSeesAnyAccountAndIbanIsNormalized() {
        when(accountRepository.findByIban(IBAN)).thenReturn(Optional.of(account(8L, "10.00")));

        AccountResponse response = service.findByIban(IBAN.toLowerCase(), true);

        assertThat(response.customerId()).isEqualTo(8L);
        verify(customerLookup, never()).currentCustomer();
    }

    // ------------------------------------------------------------------ débit / crédit

    @Test
    void debit_decreasesBalanceAndRecordsOperation() {
        Account acc = account(7L, "1000.00");
        when(operationRepository.findByOperationId("op-1")).thenReturn(Optional.empty());
        when(accountRepository.findByIban(IBAN)).thenReturn(Optional.of(acc));
        when(customerLookup.currentCustomer()).thenReturn(new CustomerSummary(7L, "Sara", "Alaoui", "s@mail.com"));
        when(operationRepository.save(any(AccountOperation.class))).thenAnswer(inv -> inv.getArgument(0));

        OperationResponse response = service.debit(IBAN, op("op-1", "250.50"), false);

        assertThat(acc.getBalance()).isEqualByComparingTo("749.50");
        assertThat(response.type()).isEqualTo(OperationType.DEBIT);
        assertThat(response.balanceAfter()).isEqualByComparingTo("749.50");
    }

    @Test
    void debit_rejectsInsufficientFunds() {
        Account acc = account(7L, "100.00");
        when(operationRepository.findByOperationId("op-1")).thenReturn(Optional.empty());
        when(accountRepository.findByIban(IBAN)).thenReturn(Optional.of(acc));

        assertThatThrownBy(() -> service.debit(IBAN, op("op-1", "100.01"), true))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo("INSUFFICIENT_FUNDS");
        assertThat(acc.getBalance()).isEqualByComparingTo("100.00");
        verify(operationRepository, never()).save(any());
    }

    @Test
    void debit_rejectsBlockedAccount() {
        Account acc = account(7L, "100.00");
        acc.setStatus(AccountStatus.BLOCKED);
        when(operationRepository.findByOperationId("op-1")).thenReturn(Optional.empty());
        when(accountRepository.findByIban(IBAN)).thenReturn(Optional.of(acc));

        assertThatThrownBy(() -> service.debit(IBAN, op("op-1", "10"), true))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo("ACCOUNT_NOT_ACTIVE");
    }

    @Test
    void debit_byClientOnAnotherCustomersAccountIsRefused() {
        when(operationRepository.findByOperationId("op-1")).thenReturn(Optional.empty());
        when(accountRepository.findByIban(IBAN)).thenReturn(Optional.of(account(8L, "100.00")));
        when(customerLookup.currentCustomer()).thenReturn(new CustomerSummary(7L, "Sara", "Alaoui", "s@mail.com"));

        assertThatThrownBy(() -> service.debit(IBAN, op("op-1", "10"), false))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(operationRepository, never()).save(any());
    }

    @Test
    void debit_replayWithSameOperationIdDoesNotDebitTwice() {
        Account acc = account(7L, "900.00");
        AccountOperation previous = new AccountOperation("op-1", acc, OperationType.DEBIT,
                new BigDecimal("100.00"), "test");
        when(operationRepository.findByOperationId("op-1")).thenReturn(Optional.of(previous));

        OperationResponse response = service.debit(IBAN, op("op-1", "100"), true);

        assertThat(response.balanceAfter()).isEqualByComparingTo("900.00");
        assertThat(acc.getBalance()).isEqualByComparingTo("900.00");
        verify(accountRepository, never()).findByIban(anyString());
        verify(operationRepository, never()).save(any());
    }

    @Test
    void debit_sameOperationIdWithDifferentAmountIsConflict() {
        Account acc = account(7L, "900.00");
        AccountOperation previous = new AccountOperation("op-1", acc, OperationType.DEBIT,
                new BigDecimal("100.00"), "test");
        when(operationRepository.findByOperationId("op-1")).thenReturn(Optional.of(previous));

        assertThatThrownBy(() -> service.debit(IBAN, op("op-1", "200"), true))
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> {
                    BusinessException be = (BusinessException) e;
                    assertThat(be.getCode()).isEqualTo("OPERATION_ID_CONFLICT");
                    assertThat(be.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                });
    }

    @Test
    void credit_increasesBalanceWithoutOwnershipCheck() {
        Account acc = account(8L, "10.00");
        when(operationRepository.findByOperationId("op-2")).thenReturn(Optional.empty());
        when(accountRepository.findByIban(IBAN)).thenReturn(Optional.of(acc));
        when(operationRepository.save(any(AccountOperation.class))).thenAnswer(inv -> inv.getArgument(0));

        OperationResponse response = service.credit(IBAN, op("op-2", "40"));

        assertThat(acc.getBalance()).isEqualByComparingTo("50.00");
        assertThat(response.type()).isEqualTo(OperationType.CREDIT);
        verify(customerLookup, never()).currentCustomer();
    }

    // ------------------------------------------------------------------ statut

    @Test
    void close_requiresZeroBalance() {
        when(accountRepository.findByIban(IBAN)).thenReturn(Optional.of(account(7L, "0.01")));

        assertThatThrownBy(() -> service.changeStatus(IBAN, AccountStatus.CLOSED))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo("BALANCE_NOT_ZERO");
    }

    @Test
    void block_thenReactivate() {
        Account acc = account(7L, "50.00");
        when(accountRepository.findByIban(IBAN)).thenReturn(Optional.of(acc));

        assertThat(service.changeStatus(IBAN, AccountStatus.BLOCKED).status()).isEqualTo(AccountStatus.BLOCKED);
        assertThat(service.changeStatus(IBAN, AccountStatus.ACTIVE).status()).isEqualTo(AccountStatus.ACTIVE);
    }
}
