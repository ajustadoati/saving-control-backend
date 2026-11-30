package com.ajustadoati.sc.adapter.rest;

import com.ajustadoati.sc.adapter.rest.dto.response.AdministrativeSummary;
import com.ajustadoati.sc.application.service.AdministrativeService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;

@RestController
@RequestMapping("/api/administrative")
@RequiredArgsConstructor
public class AdministrativeController {
  private final AdministrativeService service;

  @GetMapping("/users/{userId}")
  public AdministrativeSummary summary(@PathVariable Integer userId,
      @RequestParam(required = false) LocalDate date) {
    return service.summary(userId, date);
  }
}
