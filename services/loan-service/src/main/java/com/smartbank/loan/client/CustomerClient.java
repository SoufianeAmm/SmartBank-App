package com.smartbank.loan.client;
import org.springframework.cloud.openfeign.FeignClient; import org.springframework.web.bind.annotation.GetMapping;
@FeignClient(name="customer-service") public interface CustomerClient {
 @GetMapping("/api/customers/me") CustomerSummary me();
 record CustomerSummary(Long id,String firstName,String lastName,String email){}
}
