package com.smartbank.notification.service;

import java.time.Instant;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.smartbank.common.web.BusinessException;
import com.smartbank.common.web.ResourceNotFoundException;
import com.smartbank.notification.client.AccountClient;
import com.smartbank.notification.client.AccountLookupService;
import com.smartbank.notification.client.CustomerClient;
import com.smartbank.notification.client.CustomerLookupService;
import com.smartbank.notification.domain.Notification;
import com.smartbank.notification.domain.NotificationRepository;
import com.smartbank.notification.web.dto.NotificationResponse;

/**
 * Persistance et lecture des notifications.
 *
 * Écriture : les consommateurs Kafka appellent {@link #register(NotificationCommand)}
 * (hors contexte HTTP, sans JWT — l'email n'est envoyé que si l'événement porte l'adresse).
 * Lecture : {@code GET /api/notifications/me} identifie le client connecté via Feign
 * (JWT propagé) puis rattache les notifications par customerId ET par IBAN.
 */
@Service
@Transactional(readOnly = true)
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    private final NotificationRepository repository;
    private final NotificationMailer mailer;
    private final CustomerLookupService customerLookup;
    private final AccountLookupService accountLookup;

    public NotificationService(NotificationRepository repository, NotificationMailer mailer,
            CustomerLookupService customerLookup, AccountLookupService accountLookup) {
        this.repository = repository;
        this.mailer = mailer;
        this.customerLookup = customerLookup;
        this.accountLookup = accountLookup;
    }

    /**
     * Enregistre une notification issue d'un événement Kafka et tente l'envoi de l'email
     * si l'événement porte une adresse. Un échec d'envoi n'annule pas la persistance.
     */
    @Transactional
    public NotificationResponse register(NotificationCommand command) {
        Notification notification = new Notification();
        notification.setCustomerId(command.customerId());
        notification.setIban(command.iban());
        notification.setType(command.type());
        notification.setTitle(command.title());
        notification.setMessage(command.message());
        notification.setEmail(command.email());
        notification.setReference(command.reference());
        notification.setEmailSent(false);
        notification.setRead(false);
        // Date d'arrivée de la notification : colonne NOT NULL, utilisée pour le tri et dans l'email.
        notification.setOccurredAt(Instant.now());

        Notification saved = repository.save(notification);
        if (saved.getEmail() != null && !saved.getEmail().isBlank()) {
            // L'entité est managée par l'EntityManager : le flag emailSent est propagé au commit
            // (dirty checking), un second save() serait redondant.
            saved.setEmailSent(mailer.send(saved));
        }
        log.info("Notification {} enregistrée (type={}, customerId={}, iban={})",
                saved.getId(), saved.getType(), saved.getCustomerId(), saved.getIban());
        return NotificationResponse.from(saved);
    }

    /** Notifications du client connecté (par customerId et par ses IBANs). */
    public Page<NotificationResponse> forMe(Pageable pageable) {
        MeContext me = resolveMe();
        if (me.isEmpty()) {
            return Page.empty(pageable);
        }
        if (me.customerId() == null) {
            return repository.findByIbanIn(me.ibans(), pageable).map(NotificationResponse::from);
        }
        if (me.ibans().isEmpty()) {
            return repository.findByCustomerId(me.customerId(), pageable).map(NotificationResponse::from);
        }
        return repository.findByCustomerIdOrIbanIn(me.customerId(), me.ibans(), pageable)
                .map(NotificationResponse::from);
    }

    /** Nombre de notifications non lues du client connecté (badge du frontend). */
    public long unreadCount() {
        MeContext me = resolveMe();
        if (me.isEmpty()) {
            return 0;
        }
        if (me.customerId() == null) {
            return repository.countByIbanInAndReadFalse(me.ibans());
        }
        if (me.ibans().isEmpty()) {
            return repository.countByCustomerIdAndReadFalse(me.customerId());
        }
        return repository.countUnread(me.customerId(), me.ibans());
    }

    /**
     * Marque une notification du client connecté comme lue (idempotent).
     * Une notification qui n'appartient pas à l'appelant renvoie 404, comme si elle
     * n'existait pas (pas de fuite d'information).
     */
    @Transactional
    public NotificationResponse markAsRead(Long id) {
        MeContext me = resolveMe();
        Notification notification = repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Notification", id));
        if (!isOwnedBy(notification, me)) {
            throw new ResourceNotFoundException("Notification", id);
        }
        if (!notification.isRead()) {
            notification.setRead(true);
            repository.save(notification);
        }
        return NotificationResponse.from(notification);
    }

    private static boolean isOwnedBy(Notification notification, MeContext me) {
        return (notification.getCustomerId() != null
                && notification.getCustomerId().equals(me.customerId()))
                || (notification.getIban() != null && me.ibans().contains(notification.getIban()));
    }

    /**
     * Résout le contexte de l'utilisateur connecté : customerId (customer-service) puis
     * IBANs (account-service). Si account-service est indisponible, on dégrade : seules
     * les notifications par customerId restent visibles (virements cachées temporairement).
     * Un utilisateur sans profil client (agent/admin) obtient un contexte vide.
     */
    private MeContext resolveMe() {
        Long customerId;
        try {
            customerId = customerLookup.currentCustomer().id();
        } catch (ResourceNotFoundException e) {
            // Pas de profil client (agent/admin) : aucune notification ne lui est adressée.
            return MeContext.EMPTY;
        }
        List<String> ibans;
        try {
            ibans = accountLookup.myAccounts().stream()
                    .map(AccountClient.AccountSummary::iban)
                    .toList();
        } catch (BusinessException e) {
            log.warn("Comptes indisponibles, lecture dégradée des notifications : {}", e.toString());
            ibans = List.of();
        }
        return new MeContext(customerId, ibans);
    }

    private record MeContext(Long customerId, List<String> ibans) {

        static final MeContext EMPTY = new MeContext(null, List.of());

        boolean isEmpty() {
            return customerId == null && ibans.isEmpty();
        }
    }
}
