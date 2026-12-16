package com.smartbank.notification.listener;

import java.math.BigDecimal;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import com.smartbank.common.events.AccountCreatedEvent;
import com.smartbank.common.events.CustomerCreatedEvent;
import com.smartbank.common.events.LoanDecisionEvent;
import com.smartbank.common.events.StatementGeneratedEvent;
import com.smartbank.common.events.Topics;
import com.smartbank.common.events.TransferCompletedEvent;
import com.smartbank.common.events.TransferFailedEvent;
import com.smartbank.notification.domain.NotificationType;
import com.smartbank.notification.service.NotificationCommand;
import com.smartbank.notification.service.NotificationService;

/**
 * Consommateur des 6 topics dont notification-service est destinataire
 * (cf. README, table des topics). Chaque événement est transformé en
 * {@link NotificationCommand} : persistance + email Mailpit si l'adresse est connue.
 *
 * Limites du contrat actuel (proposé en évolution dans la PR) :
 * - les événements de virement ne portent pas de customerId ni d'email : la notification
 *   est adressée par IBAN et rattachée au client à la lecture (GET /api/notifications/me) ;
 * - l'email n'est donc envoyé que pour customer.created, seul événement transportant l'adresse.
 */
@Component
public class BankingEventsListener {

    private static final Logger log = LoggerFactory.getLogger(BankingEventsListener.class);

    /** Valeur de décision "approuvée" attendue de loan-service (à confirmer par l'équipe loan). */
    private static final String DECISION_APPROVED = "APPROVED";

    private final NotificationService notificationService;

    public BankingEventsListener(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @KafkaListener(topics = Topics.CUSTOMER_CREATED)
    public void onCustomerCreated(CustomerCreatedEvent event) {
        log.info("Nouveau client {} ({}), envoi du message de bienvenue", event.fullName(), event.email());
        notificationService.register(new NotificationCommand(
                event.customerId(), null, event.email(),
                NotificationType.WELCOME,
                "Bienvenue chez SmartBank !",
                ("Bonjour %s, votre profil client a été créé avec succès. Vous pouvez dès à présent "
                        + "être accompagné par un conseiller pour l'ouverture de vos comptes.").formatted(event.fullName()),
                event.keycloakUserId()));
    }

    @KafkaListener(topics = Topics.ACCOUNT_CREATED)
    public void onAccountCreated(AccountCreatedEvent event) {
        log.info("Nouveau compte {} pour le client {}", event.iban(), event.customerId());
        notificationService.register(new NotificationCommand(
                event.customerId(), event.iban(), null,
                NotificationType.ACCOUNT_CREATED,
                "Nouveau compte ouvert",
                "Votre compte %s n°%d a été ouvert avec succès. Son IBAN : %s.".formatted(
                        event.accountType(), event.accountId(), event.iban()),
                String.valueOf(event.accountId())));
    }

    @KafkaListener(topics = Topics.TRANSFER_COMPLETED)
    public void onTransferCompleted(TransferCompletedEvent event) {
        log.info("Virement {} confirmé : {} {} de {} vers {}", event.transferId(), event.amount(),
                event.currency(), event.sourceIban(), event.targetIban());
        // Une notification par compte concerné : l'émetteur (débité) et le destinataire (crédité).
        notificationService.register(transferCommand(event.sourceIban(),
                "Virement effectué",
                "Virement %s : %s %s débités du compte %s vers le compte %s.".formatted(
                        event.transferId(), formatAmount(event.amount()), event.currency(),
                        event.sourceIban(), event.targetIban()),
                event));
        notificationService.register(transferCommand(event.targetIban(),
                "Virement reçu",
                "Vous avez reçu %s %s du compte %s (virement %s).".formatted(
                        formatAmount(event.amount()), event.currency(), event.sourceIban(),
                        event.transferId()),
                event));
    }

    @KafkaListener(topics = Topics.TRANSFER_FAILED)
    public void onTransferFailed(TransferFailedEvent event) {
        log.info("Virement {} refusé : {}", event.transferId(), event.reason());
        notificationService.register(transferCommand(event.sourceIban(),
                "Virement refusé",
                "Votre virement %s de %s MAD vers le compte %s a été refusé : %s.".formatted(
                        event.transferId(), formatAmount(event.amount()),
                        event.targetIban(), event.reason()),
                event));
    }

    @KafkaListener(topics = Topics.LOAN_DECIDED)
    public void onLoanDecided(LoanDecisionEvent event) {
        boolean approved = DECISION_APPROVED.equalsIgnoreCase(event.decision());
        log.info("Demande de crédit {} : {}", event.loanRequestId(), event.decision());
        String message = approved
                ? ("Bonne nouvelle ! Votre demande de crédit n°%d d'un montant de %s MAD sur %d mois a été "
                        + "approuvée. Mensualité estimée : %s MAD.").formatted(event.loanRequestId(),
                                formatAmount(event.amount()), event.durationMonths(),
                                formatAmount(event.monthlyPayment()))
                : ("Votre demande de crédit n°%d d'un montant de %s MAD sur %d mois n'a pas été retenue. "
                        + "Votre conseiller reste à votre disposition pour étudier une nouvelle demande.").formatted(
                                event.loanRequestId(), formatAmount(event.amount()), event.durationMonths());
        notificationService.register(new NotificationCommand(
                event.customerId(), null, null,
                NotificationType.LOAN_DECIDED,
                approved ? "Crédit approuvé" : "Décision de crédit",
                message,
                String.valueOf(event.loanRequestId())));
    }

    @KafkaListener(topics = Topics.STATEMENT_GENERATED)
    public void onStatementGenerated(StatementGeneratedEvent event) {
        log.info("Relevé {} du compte {} disponible ({})", event.period(), event.iban(), event.fileName());
        notificationService.register(new NotificationCommand(
                event.customerId(), event.iban(), null,
                NotificationType.STATEMENT_GENERATED,
                "Relevé mensuel disponible",
                "Votre relevé bancaire %s du compte %s est disponible (%s).".formatted(
                        event.period(), event.iban(), event.fileName()),
                event.fileName()));
    }

    /**
     * Notification de virement : adressée par IBAN sans customerId connu (limite du contrat
     * actuel des événements transfer.*). L'email ne peut pas être envoyé (adresse inconnue).
     */
    private static NotificationCommand transferCommand(String iban, String title, String message,
            TransferCompletedEvent event) {
        return new NotificationCommand(null, iban, null, NotificationType.TRANSFER_COMPLETED,
                title, message, event.transferId());
    }

    private static NotificationCommand transferCommand(String iban, String title, String message,
            TransferFailedEvent event) {
        return new NotificationCommand(null, iban, null, NotificationType.TRANSFER_FAILED,
                title, message, event.transferId());
    }

    /** Montants affichés sans notation scientifique (150.50 reste 150.50). */
    private static String formatAmount(BigDecimal amount) {
        return amount == null ? "?" : amount.toPlainString();
    }
}
