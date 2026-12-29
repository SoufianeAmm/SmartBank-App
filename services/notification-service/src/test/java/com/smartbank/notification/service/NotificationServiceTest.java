package com.smartbank.notification.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import com.smartbank.common.web.BusinessException;
import com.smartbank.common.web.ResourceNotFoundException;
import com.smartbank.notification.client.AccountClient;
import com.smartbank.notification.client.AccountLookupService;
import com.smartbank.notification.client.CustomerClient;
import com.smartbank.notification.client.CustomerLookupService;
import com.smartbank.notification.domain.Notification;
import com.smartbank.notification.domain.NotificationRepository;
import com.smartbank.notification.domain.NotificationType;
import com.smartbank.notification.web.dto.NotificationResponse;

@ExtendWith(MockitoExtension.class)
class NotificationServiceTest {

    @Mock
    NotificationRepository repository;

    @Mock
    NotificationMailer mailer;

    @Mock
    CustomerLookupService customerLookup;

    @Mock
    AccountLookupService accountLookup;

    @InjectMocks
    NotificationService service;

    private static final PageRequest PAGE = PageRequest.of(0, 20);

    private static Notification notification(Long id, Long customerId, String iban, boolean read) {
        Notification n = new Notification();
        n.setId(id);
        n.setCustomerId(customerId);
        n.setIban(iban);
        n.setType(NotificationType.TRANSFER_COMPLETED);
        n.setTitle("Virement effectué");
        n.setMessage("Test");
        n.setEmail("sara@mail.com");
        n.setOccurredAt(Instant.now());
        n.setRead(read);
        return n;
    }

    private void connectedCustomer(Long customerId, String... ibans) {
        when(customerLookup.currentCustomer()).thenReturn(
                new CustomerClient.CustomerSummary(customerId, "Sara", "Alaoui", "sara@mail.com"));
        List<AccountClient.AccountSummary> accounts = java.util.Arrays.stream(ibans)
                .map(iban -> new AccountClient.AccountSummary(1L, iban, customerId, "CURRENT", "ACTIVE"))
                .toList();
        when(accountLookup.myAccounts()).thenReturn(accounts);
    }

    @Test
    void register_persistsNotificationAndFlagsEmailSent() {
        when(repository.save(any(Notification.class))).thenAnswer(inv -> {
            Notification n = inv.getArgument(0);
            n.setId(1L);
            return n;
        });
        when(mailer.send(any(Notification.class))).thenReturn(true);

        NotificationCommand command = new NotificationCommand(7L, null, "sara@mail.com",
                NotificationType.WELCOME, "Bienvenue chez SmartBank !", "Bonjour Sara", "k-7");
        NotificationResponse response = service.register(command);

        assertThat(response.id()).isEqualTo(1L);
        assertThat(response.type()).isEqualTo(NotificationType.WELCOME);
        assertThat(response.emailSent()).isTrue();
        assertThat(response.read()).isFalse();
        // La colonne occurred_at est NOT NULL : sans date, l'insertion échouait en base.
        assertThat(response.occurredAt()).isNotNull();
        verify(mailer).send(any(Notification.class));
    }

    @Test
    void register_withoutEmailDoesNotSendEmail() {
        when(repository.save(any(Notification.class))).thenAnswer(inv -> {
            Notification n = inv.getArgument(0);
            n.setId(2L);
            return n;
        });

        NotificationCommand command = new NotificationCommand(null, "IBAN-A", null,
                NotificationType.TRANSFER_COMPLETED, "Virement effectué", "Test", "TR-1");
        NotificationResponse response = service.register(command);

        assertThat(response.emailSent()).isFalse();
        verifyNoInteractions(mailer);
    }

    @Test
    void register_mailFailureDoesNotBreakPersistence() {
        when(repository.save(any(Notification.class))).thenAnswer(inv -> {
            Notification n = inv.getArgument(0);
            n.setId(3L);
            return n;
        });
        when(mailer.send(any(Notification.class))).thenReturn(false);

        NotificationCommand command = new NotificationCommand(7L, null, "sara@mail.com",
                NotificationType.WELCOME, "Bienvenue", "Test", "k-7");
        NotificationResponse response = service.register(command);

        assertThat(response.emailSent()).isFalse();
        verify(repository).save(any(Notification.class));
    }

    @Test
    void forMe_combinesCustomerIdAndIbans() {
        connectedCustomer(7L, "IBAN-A", "IBAN-B");
        when(repository.findByCustomerIdOrIbanIn(7L, List.of("IBAN-A", "IBAN-B"), PAGE))
                .thenReturn(new PageImpl<>(List.of(notification(1L, 7L, null, false))));

        var page = service.forMe(PAGE);

        assertThat(page.getContent()).hasSize(1);
        assertThat(page.getContent().get(0).id()).isEqualTo(1L);
    }

    @Test
    void forMe_withoutCustomerProfile_returnsEmptyPage() {
        when(customerLookup.currentCustomer())
                .thenThrow(new ResourceNotFoundException("Profil client", "utilisateur connecté"));

        var page = service.forMe(PAGE);

        assertThat(page.isEmpty()).isTrue();
        verifyNoInteractions(accountLookup);
        verifyNoInteractions(repository);
    }

    @Test
    void forMe_whenAccountServiceIsDown_degradesToCustomerIdOnly() {
        when(customerLookup.currentCustomer()).thenReturn(
                new CustomerClient.CustomerSummary(7L, "Sara", "Alaoui", "sara@mail.com"));
        when(accountLookup.myAccounts()).thenThrow(
                new BusinessException("ACCOUNT_SERVICE_UNAVAILABLE", "Indisponible"));
        when(repository.findByCustomerId(7L, PAGE))
                .thenReturn(new PageImpl<>(List.of(notification(1L, 7L, null, false))));

        var page = service.forMe(PAGE);

        assertThat(page.getContent()).hasSize(1);
        verify(repository).findByCustomerId(7L, PAGE);
    }

    @Test
    void forMe_whenCustomerHasNoAccount_queriesByCustomerIdOnly() {
        connectedCustomer(7L);
        when(repository.findByCustomerId(7L, PAGE))
                .thenReturn(new PageImpl<>(List.of(notification(1L, 7L, null, false))));

        var page = service.forMe(PAGE);

        assertThat(page.getContent()).hasSize(1);
        verify(repository).findByCustomerId(7L, PAGE);
    }

    @Test
    void unreadCount_combinesCustomerIdAndIbans() {
        connectedCustomer(7L, "IBAN-A");
        when(repository.countUnread(7L, List.of("IBAN-A"))).thenReturn(3L);

        assertThat(service.unreadCount()).isEqualTo(3L);
    }

    @Test
    void unreadCount_unknownProfile_isZero() {
        when(customerLookup.currentCustomer())
                .thenThrow(new ResourceNotFoundException("Profil client", "utilisateur connecté"));

        assertThat(service.unreadCount()).isZero();
        verifyNoInteractions(repository);
    }

    @Test
    void markAsRead_marksNotificationAndPersists() {
        connectedCustomer(7L);
        Notification stored = notification(1L, 7L, null, false);
        when(repository.findById(1L)).thenReturn(Optional.of(stored));

        NotificationResponse response = service.markAsRead(1L);

        assertThat(response.read()).isTrue();
        verify(repository).save(stored);
    }

    @Test
    void markAsRead_isIdempotent() {
        connectedCustomer(7L);
        Notification stored = notification(1L, 7L, null, true);
        when(repository.findById(1L)).thenReturn(Optional.of(stored));

        NotificationResponse response = service.markAsRead(1L);

        assertThat(response.read()).isTrue();
        verify(repository, never()).save(any());
    }

    @Test
    void markAsRead_ownedByIban_isAllowed() {
        connectedCustomer(7L, "IBAN-A");
        Notification stored = notification(1L, null, "IBAN-A", false);
        when(repository.findById(1L)).thenReturn(Optional.of(stored));

        NotificationResponse response = service.markAsRead(1L);

        assertThat(response.read()).isTrue();
    }

    @Test
    void markAsRead_notOwned_returns404() {
        connectedCustomer(7L, "IBAN-A");
        Notification stored = notification(1L, 9L, "IBAN-OTHER", false);
        when(repository.findById(1L)).thenReturn(Optional.of(stored));

        assertThatThrownBy(() -> service.markAsRead(1L))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void markAsRead_unknownNotification_returns404() {
        connectedCustomer(7L, "IBAN-A");
        when(repository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.markAsRead(99L))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
