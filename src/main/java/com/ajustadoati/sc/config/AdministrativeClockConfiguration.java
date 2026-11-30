package com.ajustadoati.sc.config;

import java.time.Clock;
import java.time.ZoneId;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class AdministrativeClockConfiguration {
  @Bean
  public Clock administrativeClock(@Value("${administrative.time-zone:America/Caracas}") String zone) {
    return Clock.system(ZoneId.of(zone));
  }
}
