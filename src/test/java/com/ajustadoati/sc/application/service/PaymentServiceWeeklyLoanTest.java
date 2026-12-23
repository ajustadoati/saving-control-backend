package com.ajustadoati.sc.application.service;

import com.ajustadoati.sc.adapter.rest.dto.request.*;
import com.ajustadoati.sc.adapter.rest.dto.request.enums.PaymentTypeEnum;
import com.ajustadoati.sc.adapter.rest.repository.*;
import com.ajustadoati.sc.domain.User;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;

@ExtendWith(MockitoExtension.class)
class PaymentServiceWeeklyLoanTest {
  @InjectMocks PaymentService service;
  @Mock UserRepository users;
  @Mock DefaultPaymentRepository defaults;
  @Mock PagoRepository cash;
  @Mock LoanWeeklyService weekly;
  @Test void processesBothLinesTogetherBeforeTheGenericLoopAndDoesNotDoubleBookIncome() {
    var user=User.builder().userId(1).numberId("synthetic").build();
    var date=LocalDate.of(2026,12,23);
    when(users.lockForMultipayment(1)).thenReturn(Optional.of(user));
    var principal=new PaymentDetail();principal.setPaymentType(PaymentTypeEnum.LOAN_PAYMENT);principal.setAmount(new BigDecimal("24.60"));
    var interest=new PaymentDetail();interest.setPaymentType(PaymentTypeEnum.LOAN_INTEREST_PAYMENT);interest.setAmount(new BigDecimal("7"));
    when(weekly.handles(eq(date),any())).thenReturn(true);
    when(weekly.type(any())).thenReturn(1);
    var request=new PaymentRequest();request.setUserId(1);request.setDate(date);request.setPayments(List.of(interest,principal));
    var result=service.processPayments(request);
    verify(weekly,times(1)).process(user,date,1,List.of(interest,principal));
    verify(cash,never()).saveAll(any());
    assertEquals(0,new BigDecimal("31.60").compareTo(result.getTotalPaid()));
    assertTrue(result.getPaymentStatuses().stream().allMatch(p->"SUCCESS".equals(p.getStatus())));
  }
}
