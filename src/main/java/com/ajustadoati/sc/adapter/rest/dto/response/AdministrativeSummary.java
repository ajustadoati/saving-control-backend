package com.ajustadoati.sc.adapter.rest.dto.response;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record AdministrativeSummary(
  boolean tracked, LocalDate startDate, LocalDate asOf, BigDecimal weeklyAmount,
  BigDecimal outstanding, int pendingWeeks, BigDecimal overdue, List<Week> weeks
) {
  public record Week(LocalDate date, BigDecimal paid, BigDecimal pending) {}
}
