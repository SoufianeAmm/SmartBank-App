package com.smartbank.transaction.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.batch.core.Job;
import org.springframework.batch.core.Step;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.batch.repeat.RepeatStatus;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import com.smartbank.common.events.StatementGeneratedEvent;
import com.smartbank.common.events.Topics;
import com.smartbank.transaction.client.AccountClient;
import com.smartbank.transaction.domain.Transaction;
import com.smartbank.transaction.domain.TransactionRepository;

@Configuration
public class BatchConfig {
    @Bean public Job monthlyStatementJob(JobRepository jobs, Step monthlyStatementStep) {
        return new JobBuilder("monthlyStatementJob", jobs).start(monthlyStatementStep).build();
    }
    @Bean public Step monthlyStatementStep(JobRepository jobs, PlatformTransactionManager tx,
            TransactionRepository transactions, AccountClient accounts, KafkaTemplate<String,Object> kafka,
            @Value("${smartbank.statements.output-dir:./statements}") String outputDir) {
        return new StepBuilder("monthlyStatementStep", jobs).tasklet((contribution, context) -> {
            String period = context.getStepContext().getJobParameters().get("period").toString();
            YearMonth month = YearMonth.parse(period);
            Instant from = month.atDay(1).atStartOfDay(ZoneOffset.UTC).toInstant();
            Instant to = month.plusMonths(1).atDay(1).atStartOfDay(ZoneOffset.UTC).toInstant();
            Map<String,List<Transaction>> byIban = transactions.findByOccurredAtGreaterThanEqualAndOccurredAtLessThanOrderByIbanAscOccurredAtAsc(from,to)
                    .stream().collect(Collectors.groupingBy(Transaction::getIban));
            Files.createDirectories(Path.of(outputDir));
            for (var entry : byIban.entrySet()) {
                String iban=entry.getKey(); String fileName="statement-"+period+"-"+iban.replaceAll("[^A-Za-z0-9]","_")+".csv";
                StringBuilder csv=new StringBuilder("date,transferId,direction,amount,currency,label\n");
                entry.getValue().forEach(t -> csv.append(t.getOccurredAt()).append(',').append(t.getTransferId()).append(',').append(t.getDirection()).append(',').append(t.getAmount().toPlainString()).append(',').append(t.getCurrency()).append(',').append(t.getLabel()==null?"":t.getLabel().replace(","," ")).append('\n'));
                Files.writeString(Path.of(outputDir,fileName),csv,StandardCharsets.UTF_8);
                Long customerId=accounts.byIban(iban).customerId();
                kafka.send(Topics.STATEMENT_GENERATED,iban,new StatementGeneratedEvent(iban,customerId,period,fileName,Instant.now()));
            }
            return RepeatStatus.FINISHED;
        },tx).build();
    }
}
