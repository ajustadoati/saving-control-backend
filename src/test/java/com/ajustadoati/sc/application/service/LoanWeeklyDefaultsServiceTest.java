package com.ajustadoati.sc.application.service;

import com.ajustadoati.sc.adapter.rest.repository.*;
import com.ajustadoati.sc.domain.*;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class LoanWeeklyDefaultsServiceTest {
  @Test void updatesConfiguredAmountsInPlaceAndKeepsOtherConcepts() {
    var loans=mock(LoanRepository.class);var defaults=mock(DefaultPaymentRepository.class);
    var events=mock(LoanWeeklyEventRepository.class);
    var user=User.builder().userId(1).build();
    var type=new LoanType();type.setLoanTypeId(2);
    when(loans.findByUser_UserId(1)).thenReturn(List.of(
      Loan.builder().loanType(type).loanBalance(new BigDecimal("300")).build()));
    var principal=DefaultPayment.builder().user(user).paymentName("Abono préstamos 2").amount(BigDecimal.ONE).build();
    var interest=DefaultPayment.builder().user(user).paymentName("Interés préstamos 2").amount(BigDecimal.ONE).build();
    var saving=DefaultPayment.builder().user(user).paymentName("Caja de Ahorro").amount(new BigDecimal("18")).build();
    when(defaults.findByUser_UserId(1)).thenReturn(List.of(principal,interest,saving));
    new LoanWeeklyDefaultsService(new LoanWeeklyPolicy("2026-12-23"),loans,defaults,events).synchronize(user,2);
    assertEquals(0,new BigDecimal("12").compareTo(principal.getAmount()));
    assertEquals(0,new BigDecimal("3").compareTo(interest.getAmount()));
    assertEquals(0,new BigDecimal("18").compareTo(saving.getAmount()));
    verify(defaults).save(same(principal));
    verify(defaults).save(same(interest));
    verify(defaults,never()).save(same(saving));
    verify(defaults,times(2)).save(any());
  }

  @Test void zeroesExistingDefaultsWhenThereIsNoDebtWithoutCreatingNewOnes() {
    var loans=mock(LoanRepository.class);var defaults=mock(DefaultPaymentRepository.class);
    var events=mock(LoanWeeklyEventRepository.class);
    var user=User.builder().userId(1).build();
    when(loans.findByUser_UserId(1)).thenReturn(List.of());
    var interest=DefaultPayment.builder().user(user).paymentName("Interés de préstamo").amount(BigDecimal.ONE).build();
    when(defaults.findByUser_UserId(1)).thenReturn(List.of(interest));
    new LoanWeeklyDefaultsService(new LoanWeeklyPolicy("2026-12-23"),loans,defaults,events).synchronize(user,1);
    assertEquals(0,BigDecimal.ZERO.compareTo(interest.getAmount()));
    verify(defaults,times(1)).save(same(interest));
  }

  @Test void createsOnlyTheTwoMissingDefaultsAndUsesRoundingCredit() {
    var loans=mock(LoanRepository.class);var defaults=mock(DefaultPaymentRepository.class);
    var events=mock(LoanWeeklyEventRepository.class);
    var user=User.builder().userId(1).build();
    var type=new LoanType();type.setLoanTypeId(1);
    when(loans.findByUser_UserId(1)).thenReturn(List.of(
      Loan.builder().loanType(type).loanBalance(new BigDecimal("1230")).build()));
    var credit=new LoanWeeklyEvent();credit.setCreditAfter(new BigDecimal("0.85"));
    when(events.findTopByUserIdAndLoanTypeIdOrderByIdDesc(1,1)).thenReturn(Optional.of(credit));
    var service=new LoanWeeklyDefaultsService(new LoanWeeklyPolicy("2026-12-23"),loans,defaults,events);
    var saved=new ArrayList<DefaultPayment>();
    when(defaults.findByUser_UserId(1)).thenAnswer(i->saved);
    when(defaults.save(any())).thenAnswer(i->{var d=i.<DefaultPayment>getArgument(0);if(!saved.contains(d))saved.add(d);return d;});
    service.synchronize(user,1);service.synchronize(user,1);
    assertEquals(2,saved.size());
    assertEquals("Abono a préstamo",saved.get(0).getPaymentName());
    assertEquals(0,new BigDecimal("24.60").compareTo(saved.get(0).getAmount()));
    assertEquals("Interés de préstamo",saved.get(1).getPaymentName());
    assertEquals(0,new BigDecimal("6").compareTo(saved.get(1).getAmount()));
  }

  @Test void ignoresExternalAndSharingWithoutChangingTheirDefaults() {
    var loans=mock(LoanRepository.class);var defaults=mock(DefaultPaymentRepository.class);var events=mock(LoanWeeklyEventRepository.class);
    var service=new LoanWeeklyDefaultsService(new LoanWeeklyPolicy("2026-12-23"),loans,defaults,events);
    service.synchronize(User.builder().userId(1).build(),3);
    service.synchronize(User.builder().userId(1).build(),4);
    verifyNoInteractions(loans,defaults,events);
  }

  @Test void createsP2CapitalAndInterestForThreeHundredWithoutDuplicates() {
    var loans=mock(LoanRepository.class);var defaults=mock(DefaultPaymentRepository.class);
    var events=mock(LoanWeeklyEventRepository.class);
    var user=User.builder().userId(1).build();
    var type=new LoanType();type.setLoanTypeId(2);
    when(loans.findByUser_UserId(1)).thenReturn(List.of(
      Loan.builder().loanType(type).loanBalance(new BigDecimal("300.00")).build()));
    var saved=new ArrayList<DefaultPayment>();
    when(defaults.findByUser_UserId(1)).thenAnswer(i->saved);
    when(defaults.save(any())).thenAnswer(i->{
      var payment=i.<DefaultPayment>getArgument(0);
      if(!saved.contains(payment))saved.add(payment);
      return payment;
    });
    var service=new LoanWeeklyDefaultsService(new LoanWeeklyPolicy("2026-12-23"),loans,defaults,events);
    service.synchronize(user,2);service.synchronize(user,2);
    assertEquals(2,saved.size());
    assertEquals("Abono préstamos 2",saved.get(0).getPaymentName());
    assertEquals(0,new BigDecimal("12.00").compareTo(saved.get(0).getAmount()));
    assertEquals("Interés préstamos 2",saved.get(1).getPaymentName());
    assertEquals(0,new BigDecimal("3.00").compareTo(saved.get(1).getAmount()));
  }
}
