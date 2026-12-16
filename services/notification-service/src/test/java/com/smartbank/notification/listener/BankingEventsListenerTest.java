package com.smartbank.notification.listener;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.smartbank.common.events.AccountCreatedEvent;
import com.smartbank.common.events.CustomerCreatedEvent;
import com.smartbank.common.events.LoanDecisionEvent;
import com.smartbank.common.events.StatementGeneratedEvent;
import com.smartbank.common.events.TransferCompletedEvent;
import com.smartbank.common.events.TransferFailedEvent;
import com.smartbank.notification.domain.NotificationType;
import com.smartbank.notification.service.NotificationCommand;
import com.smartbank.notification.service.NotificationService;

@ExtendWith(MockitoExtension.class)
class BankingEventsListenerTest {

    private static final Instant NOW = Instant.parse("2026-12-16T10:00:00Z");

    @Mock
    NotificationService notificationService;

    @InjectMocks
    BankingEventsListener listener;

    @Test
    void customerCreated_buildsWelcomeNotificationWithEmail() {
        listener.onCustomerCreated(new CustomerCreatedEvent(5L, "k-5", "Sara Alaoui",
                "sara@mail.com", NOW));

        ArgumentCaptor<NotificationCommand> captor = ArgumentCaptor.forClass(NotificationCommand.class);
        verify(notificationService).register(captor.capture());
        NotificationCommand command = captor.getValue();
        assertThat(command.type()).isEqualTo(NotificationType.WELCOME);
        assertThat(command.customerId()).isEqualTo(5L);
        assertThat(command.email()).isEqualTo("sara@mail.com");
        assertThat(command.title()).contains("Bienvenue");
        assertThat(command.message()).contains("Sara Alaoui");
        assertThat(command.reference()).isEqualTo("k-5");
    }

    @Test
    void accountCreated_buildsAccountNotification() {
        listener.onAccountCreated(new AccountCreatedEvent(10L, "IBAN-10", 5L, "CURRENT", NOW));

        ArgumentCaptor<NotificationCommand> captor = ArgumentCaptor.forClass(NotificationCommand.class);
        verify(notificationService).register(captor.capture());
        NotificationCommand command = captor.getValue();
        assertThat(command.type()).isEqualTo(NotificationType.ACCOUNT_CREATED);
        assertThat(command.customerId()).isEqualTo(5L);
        assertThat(command.iban()).isEqualTo("IBAN-10");
        assertThat(command.message()).contains("IBAN-10");
        assertThat(command.reference()).isEqualTo("10");
    }

    @Test
    void transferCompleted_notifiesSourceAndTargetAccounts() {
        listener.onTransferCompleted(new TransferCompletedEvent("TR-1", "IBAN-SRC", "IBAN-TGT",
                new BigDecimal("150.50"), "MAD", "Loyer", NOW));

        ArgumentCaptor<NotificationCommand> captor = ArgumentCaptor.forClass(NotificationCommand.class);
        verify(notificationService, times(2)).register(captor.capture());
        List<NotificationCommand> commands = captor.getAllValues();

        assertThat(commands).extracting(NotificationCommand::type)
                .containsOnly(NotificationType.TRANSFER_COMPLETED);
        assertThat(commands).extracting(NotificationCommand::iban)
                .containsExactly("IBAN-SRC", "IBAN-TGT");
        assertThat(commands).extracting(NotificationCommand::reference)
                .containsOnly("TR-1");
        assertThat(commands).extracting(NotificationCommand::title)
                .containsExactly("Virement effectué", "Virement reçu");
        assertThat(commands.get(0).message()).contains("150.50").contains("débités");
        assertThat(commands.get(1).message()).contains("reçu");
    }

    @Test
    void transferFailed_notifiesSourceAccountWithReason() {
        listener.onTransferFailed(new TransferFailedEvent("TR-2", "IBAN-SRC", "IBAN-TGT",
                new BigDecimal("100"), "Solde insuffisant", NOW));

        ArgumentCaptor<NotificationCommand> captor = ArgumentCaptor.forClass(NotificationCommand.class);
        verify(notificationService).register(captor.capture());
        NotificationCommand command = captor.getValue();
        assertThat(command.type()).isEqualTo(NotificationType.TRANSFER_FAILED);
        assertThat(command.iban()).isEqualTo("IBAN-SRC");
        assertThat(command.message()).contains("TR-2").contains("Solde insuffisant");
        assertThat(command.reference()).isEqualTo("TR-2");
    }

    @Test
    void loanDecided_approved_buildsPositiveNotification() {
        listener.onLoanDecided(new LoanDecisionEvent(7L, 5L, new BigDecimal("50000"), 48,
                "APPROVED", new BigDecimal("1213.30"), NOW));

        ArgumentCaptor<NotificationCommand> captor = ArgumentCaptor.forClass(NotificationCommand.class);
        verify(notificationService).register(captor.capture());
        NotificationCommand command = captor.getValue();
        assertThat(command.type()).isEqualTo(NotificationType.LOAN_DECIDED);
        assertThat(command.customerId()).isEqualTo(5L);
        assertThat(command.title()).isEqualTo("Crédit approuvé");
        assertThat(command.message()).contains("approuvée").contains("1213.30").contains("48 mois");
        assertThat(command.reference()).isEqualTo("7");
    }

    @Test
    void loanDecided_refused_buildsRefusalNotification() {
        listener.onLoanDecided(new LoanDecisionEvent(7L, 5L, new BigDecimal("50000"), 48,
                "REJECTED", null, NOW));

        ArgumentCaptor<NotificationCommand> captor = ArgumentCaptor.forClass(NotificationCommand.class);
        verify(notificationService).register(captor.capture());
        NotificationCommand command = captor.getValue();
        assertThat(command.title()).isEqualTo("Décision de crédit");
        assertThat(command.message()).contains("n'a pas été retenue");
        assertThat(command.reference()).isEqualTo("7");
    }

    @Test
    void statementGenerated_buildsStatementNotification() {
        listener.onStatementGenerated(new StatementGeneratedEvent("IBAN-10", 5L, "2026-12",
                "releve-2026-12.pdf", NOW));

        ArgumentCaptor<NotificationCommand> captor = ArgumentCaptor.forClass(NotificationCommand.class);
        verify(notificationService).register(captor.capture());
        NotificationCommand command = captor.getValue();
        assertThat(command.type()).isEqualTo(NotificationType.STATEMENT_GENERATED);
        assertThat(command.customerId()).isEqualTo(5L);
        assertThat(command.iban()).isEqualTo("IBAN-10");
        assertThat(command.message()).contains("2026-12").contains("releve-2026-12.pdf");
        assertThat(command.reference()).isEqualTo("releve-2026-12.pdf");
    }
}
