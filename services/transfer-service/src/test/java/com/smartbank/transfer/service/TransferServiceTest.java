package com.smartbank.transfer.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;

import com.smartbank.common.web.BusinessException;
import com.smartbank.transfer.client.AccountGateway;
import com.smartbank.transfer.client.AccountRejectedException;
import com.smartbank.transfer.config.TransferProperties;
import com.smartbank.transfer.domain.Transfer;
import com.smartbank.transfer.domain.TransferRepository;
import com.smartbank.transfer.domain.TransferStatus;
import com.smartbank.transfer.web.dto.TransferRequest;

import feign.RetryableException;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;

@ExtendWith(MockitoExtension.class)
class TransferServiceTest {

    private static final String SOURCE = "MA640000000000000000000001";
    private static final String TARGET = "MA640000000000000000000002";
    private static final String USER = "user-sub-123";

    @Mock
    TransferRepository repository;
    @Mock
    AccountGateway accounts;
    @Mock
    TransferEventPublisher events;

    TransferService service;

    @BeforeEach
    void setUp() {
        TransferProperties props = new TransferProperties(new BigDecimal("50000"), new BigDecimal("100000"), "MAD", "Africa/Casablanca");
        Clock clock = Clock.fixed(Instant.parse("2026-12-13T10:00:00Z"), ZoneOffset.ofHours(1));
        service = new TransferService(repository, accounts, events, props, clock);
    }

    private void newRequestWithNothingSpentToday() {
        when(repository.findByInitiatorIdAndIdempotencyKey(USER, "key-1")).thenReturn(Optional.empty());
        when(repository.sumAmountSince(eq(SOURCE), any(), any())).thenReturn(BigDecimal.ZERO);
        when(repository.save(any(Transfer.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private static TransferRequest request(String amount) {
        return new TransferRequest(SOURCE, TARGET, new BigDecimal(amount), "Loyer");
    }

    // ---------------------------------------------------------------- chemin nominal

    @Test
    void successfulTransfer_debitsThenCredits_andPublishesCompleted() {
        newRequestWithNothingSpentToday();

        Transfer t = service.initiate(request("250.00"), "key-1", USER);

        assertThat(t.getStatus()).isEqualTo(TransferStatus.COMPLETED);
        InOrder order = Mockito.inOrder(accounts, events);
        order.verify(accounts).debit(eq(SOURCE), eq(t.getId() + "-D"), eq(new BigDecimal("250.00")), anyString());
        order.verify(accounts).credit(eq(TARGET), eq(t.getId() + "-C"), eq(new BigDecimal("250.00")), anyString());
        order.verify(events).completed(t);
        verify(events, never()).failed(any());
    }

    @Test
    void ibansAreNormalized_spacesAndLowercase() {
        when(repository.findByInitiatorIdAndIdempotencyKey(USER, "key-1")).thenReturn(Optional.empty());
        when(repository.sumAmountSince(eq(SOURCE), any(), any())).thenReturn(BigDecimal.ZERO);
        when(repository.save(any(Transfer.class))).thenAnswer(inv -> inv.getArgument(0));

        Transfer t = service.initiate(new TransferRequest(" ma64 0000 0000 0000 0000 0000 01 ",
                "MA640000000000000000000002", new BigDecimal("10"), null), "key-1", USER);

        assertThat(t.getSourceIban()).isEqualTo(SOURCE);
    }

    // ---------------------------------------------------------------- idempotence

    @Test
    void replayWithSameKey_returnsExistingTransfer_withoutMovingMoneyAgain() {
        Transfer done = new Transfer("key-1", USER, SOURCE, TARGET, new BigDecimal("250.00"), "MAD", "Loyer");
        done.markDebited();
        done.markCompleted();
        when(repository.findByInitiatorIdAndIdempotencyKey(USER, "key-1")).thenReturn(Optional.of(done));

        Transfer t = service.initiate(request("250"), "key-1", USER);

        assertThat(t).isSameAs(done);
        verifyNoInteractions(accounts, events);
        verify(repository, never()).save(any());
    }

    @Test
    void sameKeyForADifferentTransfer_isRejectedWith409() {
        Transfer other = new Transfer("key-1", USER, SOURCE, TARGET, new BigDecimal("999"), "MAD", null);
        when(repository.findByInitiatorIdAndIdempotencyKey(USER, "key-1")).thenReturn(Optional.of(other));

        assertThatThrownBy(() -> service.initiate(request("250"), "key-1", USER))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo("IDEMPOTENCY_KEY_REUSED");
        verifyNoInteractions(accounts);
    }

    // ---------------------------------------------------------------- contrôles de cohérence

    @Test
    void sameSourceAndTarget_isRejected_beforeAnyMoneyMoves() {
        when(repository.findByInitiatorIdAndIdempotencyKey(USER, "key-1")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.initiate(new TransferRequest(SOURCE, SOURCE, BigDecimal.TEN, null),
                "key-1", USER))
                .extracting("code").isEqualTo("SAME_ACCOUNT");
        verifyNoInteractions(accounts);
        verify(repository, never()).save(any());
    }

    @Test
    void amountAbovePerTransferLimit_isRejected() {
        when(repository.findByInitiatorIdAndIdempotencyKey(USER, "key-1")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.initiate(request("50000.01"), "key-1", USER))
                .extracting("code").isEqualTo("AMOUNT_ABOVE_LIMIT");
        verifyNoInteractions(accounts);
    }

    @Test
    void dailyLimitExceeded_isRejected() {
        when(repository.findByInitiatorIdAndIdempotencyKey(USER, "key-1")).thenReturn(Optional.empty());
        when(repository.sumAmountSince(eq(SOURCE), any(), any())).thenReturn(new BigDecimal("99900"));

        assertThatThrownBy(() -> service.initiate(request("200"), "key-1", USER))
                .extracting("code").isEqualTo("DAILY_LIMIT_EXCEEDED");
        verifyNoInteractions(accounts);
    }

    @Test
    void dailyLimit_countsFromStartOfLocalDay() {
        when(repository.findByInitiatorIdAndIdempotencyKey(USER, "key-1")).thenReturn(Optional.empty());
        when(repository.sumAmountSince(eq(SOURCE), any(), any())).thenReturn(BigDecimal.ZERO);
        when(repository.save(any(Transfer.class))).thenAnswer(inv -> inv.getArgument(0));

        service.initiate(request("10"), "key-1", USER);

        // 13/12/2026 00:00 en UTC+1 = 12/12/2026 23:00 UTC (offset fixe : ne dépend pas de la base tz du JDK)
        verify(repository).sumAmountSince(eq(SOURCE), eq(Instant.parse("2026-12-12T23:00:00Z")), any());
    }

    // ---------------------------------------------------------------- échecs et compensation

    @Test
    void debitRefused_marksFailed_publishesFailed_andNeverCredits() {
        newRequestWithNothingSpentToday();
        when(accounts.debit(anyString(), anyString(), any(), anyString()))
                .thenThrow(new AccountRejectedException("INSUFFICIENT_FUNDS", "Solde insuffisant"));

        Transfer t = service.initiate(request("250"), "key-1", USER);

        assertThat(t.getStatus()).isEqualTo(TransferStatus.FAILED);
        assertThat(t.getFailureCode()).isEqualTo("INSUFFICIENT_FUNDS");
        verify(accounts, never()).credit(anyString(), anyString(), any(), anyString());
        verify(events).failed(t);
    }

    @Test
    void debitOnForeignOrUnknownAccount_marksFailed_butPublishesNoEvent() {
        // account-service répond 404 si le compte source n'existe pas OU n'appartient pas à l'appelant :
        // un événement porterait l'IBAN d'un tiers, qui serait notifié d'un virement qu'il n'a pas fait.
        newRequestWithNothingSpentToday();
        when(accounts.debit(anyString(), anyString(), any(), anyString()))
                .thenThrow(new AccountRejectedException("NOT_FOUND", "Compte introuvable", 404));

        Transfer t = service.initiate(request("250"), "key-1", USER);

        assertThat(t.getStatus()).isEqualTo(TransferStatus.FAILED);
        assertThat(t.getFailureCode()).isEqualTo("NOT_FOUND");
        verify(accounts, never()).credit(anyString(), anyString(), any(), anyString());
        verifyNoInteractions(events);
    }

    @Test
    void creditRefused_refundsSource_andEndsCompensated() {
        newRequestWithNothingSpentToday();
        when(accounts.credit(eq(TARGET), anyString(), any(), anyString()))
                .thenThrow(new AccountRejectedException("ACCOUNT_NOT_ACTIVE", "Le compte cible n'est pas actif"));

        Transfer t = service.initiate(request("250"), "key-1", USER);

        assertThat(t.getStatus()).isEqualTo(TransferStatus.COMPENSATED);
        assertThat(t.getFailureCode()).isEqualTo("ACCOUNT_NOT_ACTIVE");
        verify(accounts).credit(eq(SOURCE), eq(t.getId() + "-R"), eq(new BigDecimal("250")), anyString());
        verify(events).failed(t);
        verify(events, never()).completed(any());
    }

    @Test
    void accountServiceDownDuringDebit_leavesTransferPending_noEvent() {
        newRequestWithNothingSpentToday();
        when(accounts.debit(anyString(), anyString(), any(), anyString()))
                .thenThrow(CallNotPermittedException.createCallNotPermittedException(
                        CircuitBreaker.ofDefaults("account-service")));

        Transfer t = service.initiate(request("250"), "key-1", USER);

        assertThat(t.getStatus()).isEqualTo(TransferStatus.PENDING);
        verifyNoInteractions(events);
    }

    @Test
    void accountServiceDownDuringCredit_staysDebited_andDoesNotRefundBlindly() {
        newRequestWithNothingSpentToday();
        when(accounts.credit(anyString(), anyString(), any(), anyString()))
                .thenThrow(new RetryableException(503, "timeout", feign.Request.HttpMethod.POST,
                        (Long) null, Mockito.mock(feign.Request.class)));

        Transfer t = service.initiate(request("250"), "key-1", USER);

        assertThat(t.getStatus()).isEqualTo(TransferStatus.DEBITED);
        // Un seul crédit tenté (vers la cible) : aucun remboursement "à l'aveugle"
        verify(accounts, never()).credit(eq(SOURCE), anyString(), any(), anyString());
        verifyNoInteractions(events);
    }

    // ---------------------------------------------------------------- reprise

    @Test
    void resume_debitedTransfer_retriesCreditWithSameOperationId_andCompletes() {
        Transfer stuck = new Transfer("key-1", USER, SOURCE, TARGET, new BigDecimal("250"), "MAD", null);
        stuck.markDebited();
        when(repository.findById(stuck.getId())).thenReturn(Optional.of(stuck));
        when(repository.save(any(Transfer.class))).thenAnswer(inv -> inv.getArgument(0));

        Transfer t = service.resume(stuck.getId());

        assertThat(t.getStatus()).isEqualTo(TransferStatus.COMPLETED);
        verify(accounts, never()).debit(anyString(), anyString(), any(), anyString());
        verify(accounts).credit(eq(TARGET), eq(stuck.getId() + "-C"), any(), anyString());
        verify(events).completed(t);
    }

    @Test
    void resume_finalTransfer_doesNothing() {
        Transfer done = new Transfer("key-1", USER, SOURCE, TARGET, BigDecimal.TEN, "MAD", null);
        done.markFailed("INSUFFICIENT_FUNDS", "Solde insuffisant");
        when(repository.findById(done.getId())).thenReturn(Optional.of(done));

        assertThat(service.resume(done.getId())).isSameAs(done);
        verifyNoInteractions(accounts, events);
    }

    // ---------------------------------------------------------------- divers

    @Test
    void reference_isTruncatedTo140Chars_forAccountService() {
        Transfer t = new Transfer("k", USER, SOURCE, TARGET, BigDecimal.TEN, "MAD", "x".repeat(140));
        assertThat(TransferService.reference(t)).hasSize(140).startsWith("Virement " + t.getId());
    }
}
