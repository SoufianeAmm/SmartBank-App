package com.smartbank.transfer.web;

import java.net.URI;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.smartbank.common.web.BusinessException;
import com.smartbank.transfer.domain.Transfer;
import com.smartbank.transfer.domain.TransferStatus;
import com.smartbank.transfer.service.TransferService;
import com.smartbank.transfer.web.dto.TransferRequest;
import com.smartbank.transfer.web.dto.TransferResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/transfers")
@Tag(name = "Virements")
public class TransferController {

    private final TransferService service;

    public TransferController(TransferService service) {
        this.service = service;
    }

    @PostMapping
    @Operation(summary = "Effectuer un virement depuis un de ses comptes",
            description = "L'en-tête Idempotency-Key (un UUID généré par le front) garantit qu'un double clic "
                    + "ou un rejeu réseau ne crée jamais deux virements.")
    @ApiResponse(responseCode = "201", description = "Virement effectué (COMPLETED)")
    @ApiResponse(responseCode = "202", description = "Virement en cours : un service est indisponible, il sera repris")
    @ApiResponse(responseCode = "409", description = "Idempotency-Key déjà utilisée pour un autre virement")
    @ApiResponse(responseCode = "422", description = "Virement refusé (contrôle de cohérence, solde insuffisant...)")
    public ResponseEntity<?> create(
            @Parameter(description = "Identifiant unique de la demande (UUID, 64 caractères max)", required = true)
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody TransferRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        // Vérifié à la main : une contrainte sur l'en-tête activerait la validation de méthode de Spring,
        // qui renverrait les erreurs du corps dans un autre format que le ProblemDetail commun.
        String key = idempotencyKey.strip();
        if (key.isEmpty() || key.length() > 64) {
            throw new BusinessException("INVALID_IDEMPOTENCY_KEY",
                    "L'en-tête Idempotency-Key doit contenir entre 1 et 64 caractères", HttpStatus.BAD_REQUEST);
        }
        Transfer transfer = service.initiate(request, key, jwt.getSubject());
        return toResponse(transfer);
    }

    @GetMapping("/me")
    @Operation(summary = "Mes virements (paginé, du plus récent au plus ancien)")
    public Page<TransferResponse> mine(@AuthenticationPrincipal Jwt jwt,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return service.findMine(jwt.getSubject(), pageable).map(TransferResponse::from);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Détail d'un virement (demandeur ou agent/admin)")
    public TransferResponse findById(@PathVariable String id, @AuthenticationPrincipal Jwt jwt, Authentication auth) {
        return TransferResponse.from(service.findVisible(id, jwt.getSubject(), isStaff(auth)));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('AGENT','ADMIN')")
    @Operation(summary = "Tous les virements, filtrables par statut (agent/admin)",
            description = "Ex. ?status=DEBITED pour retrouver les virements interrompus à reprendre.")
    public Page<TransferResponse> findAll(@RequestParam(required = false) TransferStatus status,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return service.findByStatus(status, pageable).map(TransferResponse::from);
    }

    @PostMapping("/{id}/resume")
    @PreAuthorize("hasAnyRole('AGENT','ADMIN')")
    @Operation(summary = "Reprendre un virement interrompu (agent/admin)",
            description = "Rejoue l'étape en cours (débit, crédit ou remboursement). Sans risque : "
                    + "chaque étape est idempotente côté account-service.")
    public ResponseEntity<?> resume(@PathVariable String id) {
        return toResponse(service.resume(id));
    }

    /**
     * COMPLETED → 201, état intermédiaire → 202, échec → 422 au format ProblemDetail commun
     * (code + detail lisibles par le front comme toutes les autres erreurs, plus transferId et status).
     */
    private static ResponseEntity<?> toResponse(Transfer t) {
        return switch (t.getStatus()) {
            case COMPLETED -> ResponseEntity.created(URI.create("/api/transfers/" + t.getId()))
                    .body(TransferResponse.from(t));
            case FAILED, COMPENSATED -> {
                ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_ENTITY,
                        t.getFailureReason() != null ? t.getFailureReason() : "Virement refusé");
                pd.setProperty("code", t.getFailureCode());
                pd.setProperty("transferId", t.getId());
                pd.setProperty("transferStatus", t.getStatus());
                yield ResponseEntity.unprocessableEntity().body(pd);
            }
            default -> ResponseEntity.accepted().body(TransferResponse.from(t));
        };
    }

    private static boolean isStaff(Authentication auth) {
        return auth != null && auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_AGENT".equals(a.getAuthority()) || "ROLE_ADMIN".equals(a.getAuthority()));
    }
}
