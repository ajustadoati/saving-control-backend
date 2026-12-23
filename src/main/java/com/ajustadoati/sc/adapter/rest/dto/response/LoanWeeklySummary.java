package com.ajustadoati.sc.adapter.rest.dto.response;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record LoanWeeklySummary(boolean enabled,LocalDate startDate,LocalDate date,List<Account> accounts) {
  public record Account(int typeId,String label,BigDecimal balance,BigDecimal principalMinimum,
    BigDecimal interestDue,BigDecimal credit,BigDecimal creditUsed,BigDecimal interestSuggested,
    BigDecimal principalRate,BigDecimal interestRate,List<Week> weeks) {}
  public record Week(LocalDate date,BigDecimal openingBalance,BigDecimal principalMinimum,
    BigDecimal principalPending,BigDecimal interestDue,BigDecimal interestPending) {}
}
