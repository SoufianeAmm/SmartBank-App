package com.smartbank.transaction.web;
import java.time.YearMonth;
import org.springframework.batch.core.Job; import org.springframework.batch.core.JobParametersBuilder; import org.springframework.batch.core.launch.JobLauncher; import org.springframework.http.ResponseEntity; import org.springframework.security.access.prepost.PreAuthorize; import org.springframework.web.bind.annotation.*;
import com.smartbank.common.web.BusinessException;
@RestController @RequestMapping("/api/statements") public class StatementController {
 private final JobLauncher launcher; private final Job monthlyStatementJob;
 public StatementController(JobLauncher launcher,Job monthlyStatementJob){this.launcher=launcher;this.monthlyStatementJob=monthlyStatementJob;}
 @PostMapping("/monthly") @PreAuthorize("hasAnyRole('AGENT','ADMIN')") public ResponseEntity<?> generate(@RequestParam String period) throws Exception {
  try {YearMonth.parse(period);} catch(RuntimeException ex){throw new BusinessException("INVALID_PERIOD","La période doit être au format yyyy-MM",org.springframework.http.HttpStatus.BAD_REQUEST);}
  var execution=launcher.run(monthlyStatementJob,new JobParametersBuilder().addString("period",period).addLong("run",System.currentTimeMillis()).toJobParameters());
  return ResponseEntity.accepted().body(java.util.Map.of("jobExecutionId",execution.getId(),"status",execution.getStatus().name(),"period",period));
 }
}
