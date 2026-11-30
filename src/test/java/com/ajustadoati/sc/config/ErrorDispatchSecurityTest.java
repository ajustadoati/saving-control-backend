package com.ajustadoati.sc.config;

import com.ajustadoati.sc.application.service.CustomUserDetailsService;
import com.ajustadoati.sc.application.service.JwtTokenProvider;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.test.context.web.WebAppConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import static org.mockito.Mockito.mock;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringJUnitConfig(classes={SecurityConfig.class, ErrorDispatchSecurityTest.TestApplication.class})
@WebAppConfiguration
class ErrorDispatchSecurityTest {
  @Autowired WebApplicationContext context;
  MockMvc mvc;

  @Configuration @EnableWebMvc
  static class TestApplication {
    @Bean CustomUserDetailsService users() { return mock(CustomUserDetailsService.class); }
    @Bean JwtTokenProvider tokens() { return mock(JwtTokenProvider.class); }
    @Bean com.ajustadoati.sc.config.properties.JwtProviderProperties jwtProperties() {
      return new com.ajustadoati.sc.config.properties.JwtProviderProperties();
    }
    @Bean com.ajustadoati.sc.adapter.rest.repository.UserRepository userRepository() {
      return mock(com.ajustadoati.sc.adapter.rest.repository.UserRepository.class);
    }
    @Bean ProbeController probe() { return new ProbeController(); }
  }

  @RestController
  static class ProbeController {
    @GetMapping("/error")
    ResponseEntity<Void> error(HttpServletRequest request) {
      var code=(Integer) request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE);
      return ResponseEntity.status(code == null ? 500 : code).build();
    }
    @GetMapping("/api/administrative/users/1")
    ResponseEntity<Void> administrative() { return ResponseEntity.ok().build(); }
  }

  @BeforeEach void setup() {
    mvc=MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
  }

  @Test void internalErrorRetainsOriginalStatusInsteadOfBecomingForbidden() throws Exception {
    mvc.perform(get("/error").servletPath("/error").with(request -> {
      request.setDispatcherType(DispatcherType.ERROR);
      request.setAttribute(RequestDispatcher.ERROR_STATUS_CODE,404);
      return request;
    })).andExpect(status().isNotFound());
  }

  @Test void directAnonymousAccessToErrorRemainsForbidden() throws Exception {
    mvc.perform(get("/error").servletPath("/error")).andExpect(status().isForbidden());
  }

  @Test void administrativeStillRequiresAdmin() throws Exception {
    mvc.perform(get("/api/administrative/users/1").with(user("member").roles("USER")))
      .andExpect(status().isForbidden());
  }

  @Test void anonymousAdministrativeStillForbidden() throws Exception {
    mvc.perform(get("/api/administrative/users/1")).andExpect(status().isForbidden());
  }

  @Test void adminCanAccessAdministrative() throws Exception {
    mvc.perform(get("/api/administrative/users/1").with(user("admin").roles("ADMIN")))
      .andExpect(status().isOk());
  }

  @Test void errorDispatchDoesNotBypassAnApiPermission() throws Exception {
    mvc.perform(get("/api/administrative/users/1").with(request -> {
      request.setDispatcherType(DispatcherType.ERROR); return request;
    })).andExpect(status().isForbidden());
  }
}
