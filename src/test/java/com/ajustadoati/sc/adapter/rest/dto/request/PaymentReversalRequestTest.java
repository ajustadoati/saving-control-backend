package com.ajustadoati.sc.adapter.rest.dto.request;

import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;
import java.time.*;
import static org.junit.jupiter.api.Assertions.*;

class PaymentReversalRequestTest {
  @Test void canReverseAnExistingUpcomingCollectionBeforeWednesday() {
    try (var factory=Validation.byDefaultProvider().configure()
        .clockProvider(() -> Clock.fixed(Instant.parse("2026-12-14T16:00:00Z"),ZoneId.of("America/Caracas")))
        .buildValidatorFactory()) {
      var validator=factory.getValidator();
      assertTrue(validator.validate(new PaymentReversalRequest(1,LocalDate.of(2026,12,16),"Correccion")).isEmpty());
      assertFalse(validator.validate(new PaymentReversalRequest(1,null,"Correccion")).isEmpty());
    }
  }
}
