package com.smartbank.notification.web;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.smartbank.notification.service.NotificationService;
import com.smartbank.notification.web.dto.NotificationResponse;
import com.smartbank.notification.web.dto.UnreadCountResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * API des notifications du client connecté.
 *
 * Tout utilisateur authentifié peut appeler ces endpoints : un agent/admin sans profil
 * client obtient simplement une liste vide. Les données sont filtrées par propriétaire
 * (customerId ou IBANs résolus via customer-service / account-service).
 */
@RestController
@RequestMapping("/api/notifications")
@Tag(name = "Notifications")
public class NotificationController {

    private final NotificationService service;

    public NotificationController(NotificationService service) {
        this.service = service;
    }

    @GetMapping("/me")
    @Operation(summary = "Notifications du client connecté (paginé, plus récentes d'abord)")
    public Page<NotificationResponse> me(@PageableDefault(size = 20, sort = "occurredAt",
            direction = Sort.Direction.DESC) Pageable pageable) {
        return service.forMe(pageable);
    }

    @GetMapping("/me/unread-count")
    @Operation(summary = "Nombre de notifications non lues du client connecté")
    public UnreadCountResponse unreadCount() {
        return new UnreadCountResponse(service.unreadCount());
    }

    @PutMapping("/{id}/read")
    @Operation(summary = "Marquer une notification comme lue (idempotent)")
    public NotificationResponse markAsRead(@PathVariable Long id) {
        return service.markAsRead(id);
    }
}
