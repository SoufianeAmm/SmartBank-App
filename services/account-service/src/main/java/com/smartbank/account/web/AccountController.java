package com.smartbank.account.web;

import java.net.URI;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.smartbank.account.service.AccountService;
import com.smartbank.account.web.dto.AccountRequest;
import com.smartbank.account.web.dto.AccountResponse;
import com.smartbank.account.web.dto.OperationRequest;
import com.smartbank.account.web.dto.OperationResponse;
import com.smartbank.account.web.dto.StatusRequest;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/accounts")
@Tag(name = "Comptes")
public class AccountController {

    private final AccountService service;

    public AccountController(AccountService service) {
        this.service = service;
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('AGENT','ADMIN')")
    @Operation(summary = "Ouvrir un compte pour un client (agent/admin)")
    public ResponseEntity<AccountResponse> create(@Valid @RequestBody AccountRequest request) {
        AccountResponse created = service.create(request);
        return ResponseEntity.created(URI.create("/api/accounts/" + created.iban())).body(created);
    }

    @GetMapping("/me")
    @Operation(summary = "Comptes du client connecté")
    public List<AccountResponse> me() {
        return service.findMine();
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('AGENT','ADMIN')")
    @Operation(summary = "Comptes d'un client (agent/admin, paginé)")
    public Page<AccountResponse> findByCustomer(@RequestParam Long customerId,
            @PageableDefault(size = 20, sort = "id") Pageable pageable) {
        return service.findByCustomer(customerId, pageable);
    }

    @GetMapping("/{iban}")
    @Operation(summary = "Détail d'un compte (propriétaire ou agent/admin)")
    public AccountResponse findByIban(@PathVariable String iban, Authentication auth) {
        return service.findByIban(iban, isStaff(auth));
    }

    @GetMapping("/{iban}/operations")
    @Operation(summary = "Mouvements d'un compte (propriétaire ou agent/admin, paginé)")
    public Page<OperationResponse> operations(@PathVariable String iban, Authentication auth,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return service.findOperations(iban, isStaff(auth), pageable);
    }

    @PutMapping("/{iban}/status")
    @PreAuthorize("hasAnyRole('AGENT','ADMIN')")
    @Operation(summary = "Bloquer / réactiver / clôturer un compte (agent/admin)")
    public AccountResponse changeStatus(@PathVariable String iban, @Valid @RequestBody StatusRequest request) {
        return service.changeStatus(iban, request.status());
    }

    @PostMapping("/{iban}/debit")
    @Operation(summary = "Débiter un compte (interne, idempotent via operationId)")
    public OperationResponse debit(@PathVariable String iban, @Valid @RequestBody OperationRequest request,
            Authentication auth) {
        return service.debit(iban, request, isStaff(auth));
    }

    @PostMapping("/{iban}/credit")
    @Operation(summary = "Créditer un compte (interne, idempotent via operationId)")
    public OperationResponse credit(@PathVariable String iban, @Valid @RequestBody OperationRequest request) {
        return service.credit(iban, request);
    }

    private static boolean isStaff(Authentication auth) {
        return auth != null && auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_AGENT".equals(a.getAuthority()) || "ROLE_ADMIN".equals(a.getAuthority()));
    }
}
