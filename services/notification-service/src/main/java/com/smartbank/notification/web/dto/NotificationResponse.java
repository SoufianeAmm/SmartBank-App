package com.smartbank.notification.web.dto;

import java.time.Instant;

import com.smartbank.notification.domain.Notification;
import com.smartbank.notification.domain.NotificationType;

public record NotificationResponse(
        Long id,
        NotificationType type,
        String title,
        String message,
        String reference,
        String iban,
        boolean read,
        boolean emailSent,
        Instant occurredAt) {

    public static NotificationResponse from(Notification n) {
        return new NotificationResponse(n.getId(), n.getType(), n.getTitle(), n.getMessage(),
                n.getReference(), n.getIban(), n.isRead(), n.isEmailSent(), n.getOccurredAt());
    }
}
