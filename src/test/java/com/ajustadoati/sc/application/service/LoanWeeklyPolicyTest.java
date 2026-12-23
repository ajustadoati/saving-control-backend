package com.ajustadoati.sc.application.service;

import org.junit.jupiter.api.Test;
import java.time.LocalDate;
import static org.junit.jupiter.api.Assertions.*;

class LoanWeeklyPolicyTest {
  @Test void weeklyRulesDependOnlyOnTheStartDate() {
    var policy = new LoanWeeklyPolicy("2026-12-23");
    assertFalse(policy.active(null));
    assertFalse(policy.active(LocalDate.parse("2026-12-22")));
    assertTrue(policy.active(LocalDate.parse("2026-12-23")));
    assertTrue(policy.active(LocalDate.parse("2026-12-30")));
  }

  @Test void rejectsAStartDateThatIsNotWednesday() {
    assertThrows(IllegalArgumentException.class, () -> new LoanWeeklyPolicy("2026-12-22"));
  }
}
