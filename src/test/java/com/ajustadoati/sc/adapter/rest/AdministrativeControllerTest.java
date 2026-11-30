package com.ajustadoati.sc.adapter.rest;

import com.ajustadoati.sc.adapter.rest.dto.response.AdministrativeSummary;
import com.ajustadoati.sc.application.service.AdministrativeService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AdministrativeControllerTest {
  private AdministrativeService service;
  private MockMvc mvc;

  @BeforeEach void setup() {
    service=mock(AdministrativeService.class);
    mvc=MockMvcBuilders.standaloneSetup(new AdministrativeController(service)).build();
  }

  @ParameterizedTest
  @ValueSource(strings={"es-ES","es-VE","es-419","en-US"})
  void acceptsIsoDateRegardlessOfBrowserLanguage(String language) throws Exception {
    var date=LocalDate.of(2026,11,30);
    when(service.summary(14,date)).thenReturn(new AdministrativeSummary(false,null,date,
      BigDecimal.ONE,BigDecimal.ZERO,0,BigDecimal.ZERO,List.of()));
    mvc.perform(get("/api/administrative/users/14")
      .param("date","2026-11-30").header("Accept-Language",language)).andExpect(status().isOk());
    verify(service).summary(14,date);
  }

  @Test void supportsOmittingDate() throws Exception {
    mvc.perform(get("/api/administrative/users/14")).andExpect(status().isOk());
    verify(service).summary(14,null);
  }

  @Test void rejectsInvalidDateBeforeCallingService() throws Exception {
    mvc.perform(get("/api/administrative/users/14").param("date","not-a-date"))
      .andExpect(status().isBadRequest());
    verifyNoInteractions(service);
  }
}
