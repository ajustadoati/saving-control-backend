package com.ajustadoati.sc.application.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.DayOfWeek;

@Component
public class LoanWeeklyPolicy {
  private final LocalDate startDate;
  public LoanWeeklyPolicy(@Value("${loan.weekly.start-date:2026-12-23}") String startDate) {
    this.startDate=LocalDate.parse(startDate);
    if (this.startDate.getDayOfWeek() != DayOfWeek.WEDNESDAY) {
      throw new IllegalArgumentException("El inicio del control semanal debe ser miercoles");
    }
  }
  public LocalDate startDate() { return startDate; }
  public boolean active(LocalDate date) { return date!=null && !date.isBefore(startDate); }
  public boolean supports(Integer type) { return Integer.valueOf(1).equals(type)||Integer.valueOf(2).equals(type); }
  public BigDecimal principalRate(int type) { return new BigDecimal(type==1?"0.02":"0.04"); }
  public BigDecimal interestRate(int type) { return new BigDecimal(type==1?"0.005":"0.01"); }
}
