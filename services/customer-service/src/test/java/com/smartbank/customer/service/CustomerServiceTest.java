package com.smartbank.customer.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.kafka.core.KafkaTemplate;

import com.smartbank.common.events.CustomerCreatedEvent;
import com.smartbank.common.events.Topics;
import com.smartbank.common.web.BusinessException;
import com.smartbank.common.web.ResourceNotFoundException;
import com.smartbank.customer.domain.Customer;
import com.smartbank.customer.domain.CustomerRepository;
import com.smartbank.customer.web.dto.CustomerRequest;
import com.smartbank.customer.web.dto.CustomerResponse;

@ExtendWith(MockitoExtension.class)
class CustomerServiceTest {

    @Mock
    CustomerRepository repository;

    @Mock
    KafkaTemplate<String, Object> kafkaTemplate;

    @InjectMocks
    CustomerService service;

    private final CustomerRequest request = new CustomerRequest("Sara", "Alaoui", "Sara@Mail.com",
            "AB123456", "+212600000000", "Rabat", LocalDate.of(1995, 3, 10), null);

    @Test
    void create_savesCustomerAndPublishesEvent() {
        when(repository.existsByEmailIgnoreCase(anyString())).thenReturn(false);
        when(repository.existsByNationalId(anyString())).thenReturn(false);
        when(repository.save(any(Customer.class))).thenAnswer(inv -> {
            Customer c = inv.getArgument(0);
            c.setId(42L);
            return c;
        });

        CustomerResponse response = service.create(request);

        assertThat(response.id()).isEqualTo(42L);
        assertThat(response.email()).isEqualTo("sara@mail.com");
        verify(kafkaTemplate).send(eq(Topics.CUSTOMER_CREATED), eq("42"), any(CustomerCreatedEvent.class));
    }

    @Test
    void create_rejectsDuplicateEmail() {
        when(repository.existsByEmailIgnoreCase("Sara@Mail.com")).thenReturn(true);

        assertThatThrownBy(() -> service.create(request))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("email");
        verify(repository, never()).save(any());
        verify(kafkaTemplate, never()).send(anyString(), anyString(), any());
    }

    @Test
    void findById_throwsWhenMissing() {
        when(repository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.findById(99L)).isInstanceOf(ResourceNotFoundException.class);
    }

    private static Customer existing(Long id, String email, String nationalId, String keycloakUserId) {
        Customer c = new Customer();
        c.setId(id);
        c.setFirstName("Sara");
        c.setLastName("Alaoui");
        c.setEmail(email);
        c.setNationalId(nationalId);
        c.setKeycloakUserId(keycloakUserId);
        return c;
    }

    @Test
    void create_rejectsKeycloakUserAlreadyLinked() {
        CustomerRequest withUser = new CustomerRequest("Sara", "Alaoui", "sara@mail.com",
                "AB123456", null, null, null, "kc-1");
        when(repository.existsByEmailIgnoreCase(anyString())).thenReturn(false);
        when(repository.existsByNationalId(anyString())).thenReturn(false);
        when(repository.existsByKeycloakUserId("kc-1")).thenReturn(true);

        assertThatThrownBy(() -> service.create(withUser))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo("KEYCLOAK_USER_ALREADY_LINKED");
        verify(repository, never()).save(any());
    }

    @Test
    void update_appliesChanges() {
        Customer c = existing(1L, "sara@mail.com", "AB123456", null);
        when(repository.findById(1L)).thenReturn(Optional.of(c));

        CustomerRequest changes = new CustomerRequest("Sara", "Bennani", "sara@mail.com",
                "AB123456", "+212611111111", "Casablanca", LocalDate.of(1995, 3, 10), null);
        CustomerResponse response = service.update(1L, changes);

        assertThat(response.lastName()).isEqualTo("Bennani");
        assertThat(response.address()).isEqualTo("Casablanca");
    }

    @Test
    void update_rejectsEmailOfAnotherCustomer() {
        when(repository.findById(1L)).thenReturn(Optional.of(existing(1L, "old@mail.com", "AB123456", null)));
        when(repository.existsByEmailIgnoreCase("Sara@Mail.com")).thenReturn(true);

        assertThatThrownBy(() -> service.update(1L, request))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo("EMAIL_ALREADY_USED");
    }

    @Test
    void update_rejectsNationalIdOfAnotherCustomer() {
        when(repository.findById(1L)).thenReturn(Optional.of(existing(1L, "sara@mail.com", "CD999999", null)));
        when(repository.existsByNationalId("AB123456")).thenReturn(true);

        assertThatThrownBy(() -> service.update(1L, request))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo("NATIONAL_ID_ALREADY_USED");
    }

    @Test
    void findByKeycloakUserId_throwsWhenNoProfile() {
        when(repository.findByKeycloakUserId("kc-unknown")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.findByKeycloakUserId("kc-unknown"))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void search_withoutQueryListsAll() {
        Pageable pageable = PageRequest.of(0, 20);
        when(repository.findAll(pageable)).thenReturn(Page.empty(pageable));

        service.search("  ", pageable);

        verify(repository).findAll(pageable);
        verify(repository, never()).search(anyString(), any());
    }

    @Test
    void search_withQueryIsTrimmed() {
        Pageable pageable = PageRequest.of(0, 20);
        when(repository.search("alaoui", pageable))
                .thenReturn(new PageImpl<>(List.of(existing(1L, "sara@mail.com", "AB123456", null))));

        assertThat(service.search(" alaoui ", pageable).getContent()).hasSize(1);
    }

    @Test
    void linkKeycloakUser_linksFreeUser() {
        Customer c = existing(1L, "sara@mail.com", "AB123456", null);
        when(repository.findById(1L)).thenReturn(Optional.of(c));
        when(repository.existsByKeycloakUserId("kc-1")).thenReturn(false);

        service.linkKeycloakUser(1L, "kc-1");

        assertThat(c.getKeycloakUserId()).isEqualTo("kc-1");
    }

    @Test
    void linkKeycloakUser_isIdempotentForSameUser() {
        when(repository.findById(1L)).thenReturn(Optional.of(existing(1L, "sara@mail.com", "AB123456", "kc-1")));

        service.linkKeycloakUser(1L, "kc-1");

        verify(repository, never()).existsByKeycloakUserId(anyString());
    }

    @Test
    void linkKeycloakUser_refusesCustomerAlreadyLinkedToAnotherUser() {
        when(repository.findById(1L)).thenReturn(Optional.of(existing(1L, "sara@mail.com", "AB123456", "kc-1")));

        assertThatThrownBy(() -> service.linkKeycloakUser(1L, "kc-2"))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo("CUSTOMER_ALREADY_LINKED");
    }
}
