package com.smartbank.notification.service;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;

import com.smartbank.notification.domain.Notification;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;

/**
 * Envoi des emails HTML vers Mailpit (faux SMTP de démonstration, interface sur
 * http://localhost:8025). L'expéditeur vient du Config Server (smartbank.mail.from).
 *
 * L'envoi ne doit JAMAIS faire échouer la consommation d'un événement Kafka :
 * toute erreur (SMTP indisponible, adresse invalide...) est journalisée et la méthode
 * renvoie false ; la notification reste persistée avec emailSent = false.
 */
@Component
public class NotificationMailer {

    private static final Logger log = LoggerFactory.getLogger(NotificationMailer.class);

    private static final DateTimeFormatter DATE_FORMAT =
            DateTimeFormatter.ofPattern("dd/MM/yyyy 'à' HH:mm").withZone(ZoneId.systemDefault());

    private final JavaMailSender mailSender;
    private final String from;

    public NotificationMailer(JavaMailSender mailSender,
            @Value("${smartbank.mail.from:no-reply@smartbank.local}") String from) {
        this.mailSender = mailSender;
        this.from = from;
    }

    /**
     * Tente l'envoi du mail HTML pour la notification donnée.
     * @return true si l'email a été envoyé, false sinon (erreur journalisée)
     */
    public boolean send(Notification notification) {
        if (notification.getEmail() == null || notification.getEmail().isBlank()) {
            return false;
        }
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, "UTF-8");
            helper.setFrom(from);
            helper.setTo(notification.getEmail());
            helper.setSubject(notification.getTitle());
            helper.setText(buildHtml(notification), true);
            mailSender.send(message);
            log.info("Email envoyé à {} (notification {} : {})",
                    notification.getEmail(), notification.getId(), notification.getTitle());
            return true;
        } catch (MessagingException | MailException e) {
            log.warn("Échec de l'envoi de l'email pour la notification {} : {}",
                    notification.getId(), e.toString());
            return false;
        }
    }

    private String buildHtml(Notification notification) {
        String occurredAt = DATE_FORMAT.format(notification.getOccurredAt());
        return """
                <div style="max-width:520px;margin:0 auto;font-family:Arial,Helvetica,sans-serif;
                            border:1px solid #e2e8f0;border-radius:8px;overflow:hidden">
                  <div style="background:#1e3a5f;color:#ffffff;padding:16px 24px;font-size:18px;font-weight:bold">
                    SmartBank
                  </div>
                  <div style="padding:24px">
                    <h2 style="margin:0 0 12px;font-size:16px;color:#1e3a5f">%s</h2>
                    <p style="margin:0;color:#333333;line-height:1.5">%s</p>
                    <p style="margin:16px 0 0;color:#8492a6;font-size:12px">
                      Reçu le %s
                    </p>
                  </div>
                  <div style="background:#f7fafc;padding:12px 24px;color:#8492a6;font-size:11px">
                    SmartBank — plateforme de démonstration, aucun email réel n'est envoyé (Mailpit).
                  </div>
                </div>
                """.formatted(escapeHtml(notification.getTitle()),
                escapeHtml(notification.getMessage()), occurredAt);
    }

    /** Échappe les caractères HTML des données issues des événements (titre / message). */
    private static String escapeHtml(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;");
    }
}
