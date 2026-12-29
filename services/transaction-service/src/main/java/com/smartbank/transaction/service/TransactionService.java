package com.smartbank.transaction.service;
import java.time.*;
import java.time.format.DateTimeParseException;
import java.util.*;
import org.springframework.stereotype.Service;
import com.smartbank.common.web.BusinessException;
import com.smartbank.common.web.ResourceNotFoundException;
import com.smartbank.transaction.client.AccountClient;
import com.smartbank.transaction.domain.Transaction;
import com.smartbank.transaction.domain.TransactionRepository;
import feign.FeignException;
@Service
public class TransactionService {
    private final TransactionRepository repository; private final AccountClient accounts;
    public TransactionService(TransactionRepository repository,AccountClient accounts){this.repository=repository;this.accounts=accounts;}
    public List<Transaction> mine(Instant from,Instant to){return accounts.mine().stream().flatMap(a->range(a.iban(),from,to).stream()).sorted(Comparator.comparing(Transaction::getOccurredAt).reversed()).toList();}
    public List<Transaction> byIban(String iban,Instant from,Instant to,boolean staff){
        if(!staff){try{accounts.byIban(iban);}catch(FeignException.NotFound e){throw new ResourceNotFoundException("Compte",iban);}}
        return range(iban,from,to);
    }
    private List<Transaction> range(String iban,Instant from,Instant to){
        if(from!=null&&to!=null&&!from.isBefore(to)) throw new BusinessException("INVALID_DATE_RANGE","La date de début doit précéder la date de fin");
        return repository.findByIbanAndOccurredAtGreaterThanEqualAndOccurredAtLessThanOrderByOccurredAtDesc(iban,from==null?Instant.EPOCH:from,to==null?Instant.parse("9999-12-31T23:59:59Z"):to);
    }
}
