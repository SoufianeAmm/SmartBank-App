package com.smartbank.notification.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.smartbank.common.security.SmartbankSecurityAutoConfiguration;
import com.smartbank.common.web.SmartbankWebAutoConfiguration;
import com.smartbank.notification.domain.NotificationType;
import com.smartbank.notification.service.NotificationService;
import com.smartbank.notification.web.dto.NotificationResponse;

@WebMvcTest(NotificationController.class)
@ImportAutoConfiguration({SmartbankSecurityAutoConfiguration.class, SmartbankWebAutoConfiguration.class})
class NotificationControllerTest {

    @Autowired
    MockMvc mvc;

    @MockitoBean
    NotificationService service;

    @MockitoBean
    JwtDecoder jwtDecoder;

    private static NotificationResponse sample(long id, boolean read) {
        return new NotificationResponse(id, NotificationType.WELCOME, "Bienvenue chez SmartBank !",
                "Bonjour Sara", "k-5", null, read, true, Instant.parse("2026-12-16T10:00:00Z"));
    }

    @Test
    void anonymousRequestIsRejected() throws Exception {
        mvc.perform(get("/api/notifications/me")).andExpect(status().isUnauthorized());
    }

    @Test
    void clientGetsOwnNotifications() throws Exception {
        when(service.forMe(any())).thenReturn(new PageImpl<>(List.of(sample(1L, false)),
                PageRequest.of(0, 20), 1));

        mvc.perform(get("/api/notifications/me")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_CLIENT"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(1))
                .andExpect(jsonPath("$.content[0].title").value("Bienvenue chez SmartBank !"))
                .andExpect(jsonPath("$.content[0].read").value(false));
    }

    @Test
    void clientGetsUnreadCount() throws Exception {
        when(service.unreadCount()).thenReturn(3L);

        mvc.perform(get("/api/notifications/me/unread-count")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_CLIENT"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(3));
    }

    @Test
    void clientMarksNotificationAsRead() throws Exception {
        when(service.markAsRead(1L)).thenReturn(sample(1L, true));

        mvc.perform(put("/api/notifications/1/read")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_CLIENT"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.read").value(true));
    }
}
