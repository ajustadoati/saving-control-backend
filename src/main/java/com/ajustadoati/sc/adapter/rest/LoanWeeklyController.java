package com.ajustadoati.sc.adapter.rest;

import com.ajustadoati.sc.adapter.rest.dto.response.LoanWeeklySummary;
import com.ajustadoati.sc.application.service.LoanWeeklyService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;

@RestController @RequestMapping("/api/loan-weekly") @RequiredArgsConstructor
public class LoanWeeklyController {
  private final LoanWeeklyService service;
  @GetMapping("/users/{userId}")
  public LoanWeeklySummary summary(@PathVariable("userId") Integer userId,
      @RequestParam(value="date",required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate date) {
    return service.summary(userId,date);
  }
}
