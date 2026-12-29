package com.smartbank.loan.web;
import java.net.URI; import org.springframework.data.domain.*; import org.springframework.data.web.PageableDefault; import org.springframework.http.ResponseEntity; import org.springframework.security.access.prepost.PreAuthorize; import org.springframework.web.bind.annotation.*; import com.smartbank.loan.domain.LoanRequest; import com.smartbank.loan.service.LoanService; import com.smartbank.loan.web.LoanDtos.*; import jakarta.validation.Valid;
@RestController @RequestMapping("/api/loans") public class LoanController {
 private final LoanService service; public LoanController(LoanService s){service=s;}
 @PostMapping("/simulate") public SimulationResponse simulate(@Valid @RequestBody SimulationRequest r){return service.simulate(r);}
 @PostMapping public ResponseEntity<LoanResponse> apply(@Valid @RequestBody SimulationRequest r){LoanRequest l=service.apply(r);return ResponseEntity.created(URI.create("/api/loans/"+l.getId())).body(LoanResponse.from(l));}
 @GetMapping("/me") public Page<LoanResponse> mine(@PageableDefault(size=20,sort="createdAt",direction=Sort.Direction.DESC) Pageable p){return service.mine(p).map(LoanResponse::from);}
 @GetMapping @PreAuthorize("hasAnyRole('AGENT','ADMIN')") public Page<LoanResponse> all(@PageableDefault(size=20,sort="createdAt",direction=Sort.Direction.DESC) Pageable p){return service.all(p).map(LoanResponse::from);}
 @PostMapping("/{id}/decision") @PreAuthorize("hasAnyRole('AGENT','ADMIN')") public LoanResponse decide(@PathVariable Long id,@Valid @RequestBody DecisionRequest d){return LoanResponse.from(service.decide(id,d));}
}
