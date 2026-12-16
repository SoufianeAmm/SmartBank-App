package com.smartbank.notification.service;

import com.smartbank.notification.domain.NotificationType;

/**
 * Notification "en attente d'enregistrement", construite par les consommateurs Kafka
 * à partir d'un événement métier. Le service de persistance ({@link NotificationService})
 * s'occupe du reste : insertion en base puis envoi de l'email si une adresse est connue.
 *
 * @param customerId destinataire connu via l'événement (null pour les virements)
 * @param iban       compte destinataire (virements, relevés) ; null sinon
 * @param email      adresse email si l'événement la transporte (customer.created) ; null sinon
 * @param type       type de notification (reflète le topic consommé)
 * @param title      titre court affiché dans l'UI et utilisé comme sujet d'email
 * @param message    message lisible construit à partir des données de l'événement
 * @param reference  identifiant externe (transferId, n° de demande, nom de fichier...)
 */
public record NotificationCommand(
        Long customerId,
        String iban,
        String email,
        NotificationType type,
        String title,
        String message,
        String reference) {
}
