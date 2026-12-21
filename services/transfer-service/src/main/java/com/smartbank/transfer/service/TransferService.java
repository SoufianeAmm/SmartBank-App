package com.smartbank.transfer.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.smartbank.common.web.BusinessException;
import com.smartbank.common.web.ResourceNotFoundException;
import com.smartbank.transfer.client.AccountGateway;
import com.smartbank.transfer.client.AccountRejectedException;
import com.smartbank.transfer.config.TransferProperties;
import com.smartbank.transfer.domain.Transfer;
import com.smartbank.transfer.domain.TransferRepository;
import com.smartbank.transfer.domain.TransferStatus;
import com.smartbank.transfer.web.dto.TransferRequest;

/**
 * Orchestrateur de la saga de virement.
 *
 * <p>Volontairement SANS @Transactional global : on ne garde jamais une transaction base ouverte
 * pendant un appel réseau. Chaque changement d'état est enregistré tout de suite (save), ce qui
 * permet de reprendre un virement interrompu exactement là où il s'est arrêté.</p>
 *
 * <p>Garantie : l'argent n'est jamais créé ni perdu. Chaque appel à account-service porte un
 * operationId dérivé de l'id du virement (id-D, id-C, id-R) : rejouer une étape est sans effet
 * si elle a déjà été appliquée.</p>
 */
@Service
public class TransferService {

    private static final Logger log = LoggerFactory.getLogger(TransferService.class);

    /** Statuts qui ne consomment pas le plafond journalier. */
    private static final Set<TransferStatus> NOT_COUNTED = EnumSet.of(TransferStatus.FAILED, TransferStatus.COMPENSATED);

    private final TransferRepository repository;
    private final AccountGateway accounts;
    private final TransferEventPublisher events;
    private final TransferProperties properties;
    private final Clock clock;

    public TransferService(TransferRepository repository, AccountGateway accounts, TransferEventPublisher events,
            TransferProperties properties, Clock clock) {
        this.repository = repository;
        this.accounts = accounts;
        this.events = events;
        this.properties = properties;
        this.clock = clock;
    }

    // ---------------------------------------------------------------- demande de virement

    public Transfer initiate(TransferRequest request, String idempotencyKey, String initiatorId) {
        String source = normalizeIban(request.sourceIban());
        String target = normalizeIban(request.targetIban());

        // 1. Idempotence : même clé = même virement, on renvoie le résultat déjà connu.
        var existing = repository.findByInitiatorIdAndIdempotencyKey(initiatorId, idempotencyKey);
        if (existing.isPresent()) {
            Transfer t = existing.get();
            if (!t.isSameRequest(source, target, request.amount())) {
                throw new BusinessException("IDEMPOTENCY_KEY_REUSED",
                        "Cette Idempotency-Key a déjà été utilisée pour un autre virement", HttpStatus.CONFLICT);
            }
            log.info("Rejeu de la demande {} : virement {} déjà {}", idempotencyKey, t.getId(), t.getStatus());
            return t;
        }

        // 2. Contrôles de cohérence AVANT de toucher à l'argent.
        checkConsistency(source, target, request.amount());

        // 3. Enregistrement PENDING, puis exécution de la saga.
        Transfer transfer = repository.save(new Transfer(idempotencyKey, initiatorId, source, target,
                request.amount(), properties.currency(), clean(request.label())));
        return run(transfer);
    }

    /** Reprise d'un virement resté dans un état intermédiaire (panne pendant la saga). */
    public Transfer resume(String transferId) {
        Transfer transfer = repository.findById(transferId)
                .orElseThrow(() -> new ResourceNotFoundException("Virement", transferId));
        if (transfer.getStatus().isFinal()) {
            return transfer;
        }
        log.info("Reprise du virement {} depuis l'état {}", transferId, transfer.getStatus());
        return run(transfer);
    }

    // ---------------------------------------------------------------- lecture

    public Page<Transfer> findMine(String initiatorId, Pageable pageable) {
        return repository.findByInitiatorId(initiatorId, pageable);
    }

    public Page<Transfer> findByStatus(TransferStatus status, Pageable pageable) {
        return status == null ? repository.findAll(pageable) : repository.findByStatus(status, pageable);
    }

    /** Le demandeur voit son virement, un agent/admin voit tout ; sinon 404 (on ne révèle pas son existence). */
    public Transfer findVisible(String transferId, String initiatorId, boolean staff) {
        Transfer transfer = repository.findById(transferId)
                .orElseThrow(() -> new ResourceNotFoundException("Virement", transferId));
        if (!staff && !transfer.getInitiatorId().equals(initiatorId)) {
            throw new ResourceNotFoundException("Virement", transferId);
        }
        return transfer;
    }

    // ---------------------------------------------------------------- saga

    /**
     * Fait avancer la saga autant que possible depuis l'état courant.
     * Panne technique (service injoignable, circuit ouvert...) : on s'arrête et le virement
     * reste dans son état intermédiaire, sans jamais deviner si l'opération a eu lieu.
     */
    Transfer run(Transfer t) {
        if (t.getStatus() == TransferStatus.PENDING) {
            try {
                accounts.debit(t.getSourceIban(), t.debitOperationId(), t.getAmount(), reference(t));
                t.markDebited();
                t = repository.save(t);
            } catch (BusinessException rejected) {
                t.markFailed(rejected.getCode(), rejected.getMessage());
                t = repository.save(t);
                // Compte source inexistant ou appartenant à quelqu'un d'autre : PAS d'événement.
                // Il porterait l'IBAN d'un tiers, qui serait notifié d'un virement qu'il n'a jamais fait.
                // L'initiateur, lui, reçoit déjà le refus dans la réponse HTTP (422).
                if (!(rejected instanceof AccountRejectedException ar && ar.isAccountInaccessible())) {
                    events.failed(t);
                }
                return t;
            } catch (RuntimeException technical) {
                return interrupted(t, "débit", technical);
            }
        }

        if (t.getStatus() == TransferStatus.DEBITED) {
            try {
                accounts.credit(t.getTargetIban(), t.creditOperationId(), t.getAmount(), reference(t));
                t.markCompleted();
                t = repository.save(t);
                events.completed(t);
                return t;
            } catch (BusinessException rejected) {
                // Débit fait mais crédit impossible (compte cible inexistant, bloqué...) : on rembourse.
                t.startCompensation(rejected.getCode(), rejected.getMessage());
                t = repository.save(t);
            } catch (RuntimeException technical) {
                // On ne sait pas si le crédit a eu lieu : on NE rembourse PAS à l'aveugle.
                // Une reprise rejouera le crédit avec le même operationId (sans risque).
                return interrupted(t, "crédit", technical);
            }
        }

        if (t.getStatus() == TransferStatus.COMPENSATING) {
            try {
                accounts.credit(t.getSourceIban(), t.refundOperationId(), t.getAmount(),
                        "Remboursement virement " + t.getId());
                t.markCompensated();
                t = repository.save(t);
                events.failed(t);
            } catch (RuntimeException e) {
                log.error("Remboursement du virement {} impossible pour l'instant : {}", t.getId(), e.toString());
            }
        }
        return t;
    }

    private Transfer interrupted(Transfer t, String step, RuntimeException cause) {
        log.warn("Virement {} interrompu pendant le {} (reste {}) : {}", t.getId(), step, t.getStatus(),
                cause.toString());
        return t;
    }

    // ---------------------------------------------------------------- contrôles

    private void checkConsistency(String source, String target, BigDecimal amount) {
        if (amount.signum() <= 0) {
            throw new BusinessException("INVALID_AMOUNT", "Le montant doit être positif");
        }
        if (source.equals(target)) {
            throw new BusinessException("SAME_ACCOUNT", "Le compte source et le compte bénéficiaire sont identiques");
        }
        if (amount.compareTo(properties.maxAmountPerTransfer()) > 0) {
            throw new BusinessException("AMOUNT_ABOVE_LIMIT", "Montant supérieur au plafond par virement ("
                    + properties.maxAmountPerTransfer() + " " + properties.currency() + ")");
        }
        Instant startOfDay = LocalDate.now(clock).atStartOfDay(clock.getZone()).toInstant();
        BigDecimal alreadyToday = repository.sumAmountSince(source, startOfDay, NOT_COUNTED);
        if (alreadyToday.add(amount).compareTo(properties.dailyLimit()) > 0) {
            throw new BusinessException("DAILY_LIMIT_EXCEEDED", "Plafond journalier dépassé (" + properties.dailyLimit()
                    + " " + properties.currency() + ", déjà engagé aujourd'hui : " + alreadyToday + ")");
        }
    }

    /** account-service limite la référence à 140 caractères. */
    static String reference(Transfer t) {
        String full = t.getLabel() == null ? "Virement " + t.getId() : "Virement " + t.getId() + " - " + t.getLabel();
        return full.length() <= 140 ? full : full.substring(0, 140);
    }

    /** Même règle qu'account-service : majuscules, sans espaces. */
    static String normalizeIban(String iban) {
        return iban == null ? null : iban.replaceAll("\\s+", "").toUpperCase(Locale.ROOT);
    }

    private static String clean(String label) {
        return label == null || label.isBlank() ? null : label.strip();
    }
}
