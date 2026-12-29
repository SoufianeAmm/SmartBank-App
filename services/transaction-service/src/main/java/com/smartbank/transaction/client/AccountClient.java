package com.smartbank.transaction.client;
import java.util.List;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
@FeignClient(name="account-service")
public interface AccountClient {
    @GetMapping("/api/accounts/me") List<AccountSummary> mine();
    @GetMapping("/api/accounts/{iban}") AccountSummary byIban(@PathVariable("iban") String iban);
    record AccountSummary(String iban, Long customerId) {}
}
