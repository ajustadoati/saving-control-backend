package com.ajustadoati.sc.application.service;

import com.ajustadoati.sc.adapter.rest.dto.request.*;
import com.ajustadoati.sc.adapter.rest.dto.request.enums.PaymentTypeEnum;
import com.ajustadoati.sc.adapter.rest.repository.*;
import com.ajustadoati.sc.domain.User;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentServiceAdministrativeTest {
  @org.mockito.Mock LoanWeeklyService loanWeeklyService;
  @InjectMocks PaymentService service;
  @Mock UserRepository users;
  @Mock DefaultPaymentRepository defaults;
  @Mock PagoRepository cash;
  @Mock AdministrativeService administrative;
  private final User user = User.builder().userId(1).numberId("test-admin").build();
  private final LocalDate date = LocalDate.of(2026,11,30);

  @BeforeEach void setup() {
    when(users.lockForMultipayment(1)).thenReturn(Optional.of(user));
  }
  private PaymentRequest request() {
    var detail = new PaymentDetail();
    detail.setPaymentType(PaymentTypeEnum.ADMINISTRATIVE);
    detail.setAmount(BigDecimal.ONE);
    var request = new PaymentRequest();
    request.setUserId(1); request.setDate(date); request.setPayments(List.of(detail));
    return request;
  }
  @Test void delegatesWithoutCreatingASecondCashEntry() {
    when(administrative.isTracked(1,date)).thenReturn(true);
    var request=request();
    assertEquals(BigDecimal.ONE,service.processPayments(request).getTotalPaid());
    verify(administrative).register(user,date,request.getPayments().getFirst());
    verify(cash,never()).saveAll(any());
  }
  @Test void invalidWeeklyAbonoFailsTheBatchRatherThanBeingSwallowed() {
    when(administrative.isTracked(1,date)).thenReturn(true);
    doThrow(new IllegalArgumentException("no advances")).when(administrative).register(any(),any(),any());
    assertThrows(IllegalArgumentException.class,()->service.processPayments(request()));
    verify(cash,never()).saveAll(any());
  }
  @Test void rejectsDuplicateAdministrativeLines() {
    var request=request();
    var detail=request.getPayments().getFirst();
    request.setPayments(List.of(detail,detail));
    assertThrows(IllegalArgumentException.class,()->service.processPayments(request));
    verifyNoInteractions(administrative,cash);
  }
}
