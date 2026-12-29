package com.smartbank.transaction.web;
import java.time.*;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import com.smartbank.transaction.domain.Transaction;
import com.smartbank.transaction.service.TransactionService;
@RestController @RequestMapping("/api/transactions")
public class TransactionController {
    private final TransactionService service;
    public TransactionController(TransactionService service){this.service=service;}
    @GetMapping("/me") public List<Transaction> mine(@RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate from,@RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate to){return service.mine(start(from),end(to));}
    @GetMapping public List<Transaction> byAccount(@RequestParam String iban,@RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate from,@RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate to,Authentication auth){return service.byIban(iban,start(from),end(to),staff(auth));}
    static Instant start(LocalDate d){return d==null?null:d.atStartOfDay(ZoneOffset.UTC).toInstant();}
    static Instant end(LocalDate d){return d==null?null:d.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();}
    static boolean staff(Authentication a){return a!=null&&a.getAuthorities().stream().anyMatch(x->x.getAuthority().equals("ROLE_AGENT")||x.getAuthority().equals("ROLE_ADMIN"));}
}
