package com.smartbank.notification.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Properties;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;

import com.smartbank.notification.domain.Notification;
import com.smartbank.notification.domain.NotificationType;

import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;

@ExtendWith(MockitoExtension.class)
class NotificationMailerTest {

    private static final String FROM = "no-reply@smartbank.local";

    @Mock
    JavaMailSender mailSender;

    private NotificationMailer mailer() {
        return new NotificationMailer(mailSender, FROM);
    }

    private Notification notification(String email) {
        Notification n = new Notification();
        n.setId(1L);
        n.setType(NotificationType.WELCOME);
        n.setTitle("Bienvenue chez SmartBank !");
        n.setMessage("Bonjour <Sara>, votre profil client a été créé.");
        n.setEmail(email);
        n.setOccurredAt(Instant.parse("2026-12-16T10:15:00Z"));
        return n;
    }

    @Test
    void send_buildsHtmlEmailAndReturnsTrue() throws Exception {
        when(mailSender.createMimeMessage())
                .thenReturn(new MimeMessage(Session.getInstance(new Properties())));

        boolean sent = mailer().send(notification("sara@mail.com"));

        assertThat(sent).isTrue();
        verify(mailSender).send(any(MimeMessage.class));
    }

    @Test
    void send_withoutRecipientEmail_returnsFalse() {
        boolean sent = mailer().send(notification(null));

        assertThat(sent).isFalse();
        verify(mailSender, never()).send(any(MimeMessage.class));
    }

    @Test
    void send_smtpFailure_returnsFalseInsteadOfThrowing() throws Exception {
        when(mailSender.createMimeMessage())
                .thenReturn(new MimeMessage(Session.getInstance(new Properties())));
        doThrow(new MailSendException("SMTP indisponible"))
                .when(mailSender).send(any(MimeMessage.class));

        boolean sent = mailer().send(notification("sara@mail.com"));

        assertThat(sent).isFalse();
    }
}
