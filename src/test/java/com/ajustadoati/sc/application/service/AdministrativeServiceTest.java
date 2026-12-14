package com.ajustadoati.sc.application.service;

import com.ajustadoati.sc.adapter.rest.dto.request.PaymentDetail;
import com.ajustadoati.sc.adapter.rest.repository.*;
import com.ajustadoati.sc.domain.*;
import com.ajustadoati.sc.application.service.dto.enums.TipoPagoEnum;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdministrativeServiceTest {
  @Mock AdministrativeAccountRepository accounts;
  @Mock AdministrativeAllocationRepository allocations;
  @Mock PagoRepository cash;
  @Mock ContributionRepository contributions;
  @Mock ContributionPaymentRepository contributionPayments;
  @Mock BalanceHistoryService history;

  private AdministrativeService service;
  private final User user = User.builder().userId(1).numberId("admin-test").build();
  private final LocalDate start = LocalDate.of(2026, 12, 2);
  private final LocalDate next = start.plusWeeks(1);

  @BeforeEach void setup() {
    service = new AdministrativeService(accounts, allocations, cash, contributions, contributionPayments, history,
      Clock.fixed(Instant.parse("2026-12-09T16:00:00Z"), ZoneId.of("America/Caracas")));
  }

  private void enroll() {
    var account = new AdministrativeAccount();
    account.setUserId(1);
    account.setStartDate(start);
    when(accounts.findById(1)).thenReturn(Optional.of(account));
  }

  private PaymentDetail payment(String amount) {
    var detail = new PaymentDetail();
    detail.setAmount(new BigDecimal(amount));
    return detail;
  }

  @Test void excludesPeopleWithoutEnrollment() {
    assertFalse(service.summary(1, next).tracked());
    verifyNoInteractions(allocations);
  }

  @Test void doesNotInventDebtBeforeOpening() {
    enroll();
    var result = service.summary(1, start.minusDays(1));
    assertEquals(0, result.pendingWeeks());
    assertEquals(0, result.outstanding().signum());
  }

  @Test void accruesOneDollarEveryWednesdayAndSeparatesArrears() {
    enroll();
    var result = service.summary(1, next);
    assertEquals(2, result.pendingWeeks());
    assertEquals(new BigDecimal("2.00"), result.outstanding());
    assertEquals(new BigDecimal("1.00"), result.overdue());
  }

  @Test void upcomingWednesdayUsesSelectedDateNotToday() {
    enroll();
    service = new AdministrativeService(accounts, allocations, cash, contributions, contributionPayments, history,
      Clock.fixed(Instant.parse("2026-12-14T16:00:00Z"), ZoneId.of("America/Caracas")));
    var selected = LocalDate.of(2026,12,16);
    var result = service.summary(1, selected);
    assertEquals(selected, result.asOf());
    assertEquals(3, result.pendingWeeks());
    assertEquals(new BigDecimal("3.00"), result.outstanding());
    verify(allocations).findAtDate(1,selected);
  }

  @Test void omittedDateStillDefaultsToToday() {
    enroll();
    assertEquals(next, service.summary(1,null).asOf());
  }

  @Test void recognizesExistingAndPartialPayments() {
    enroll();
    var paid = new AdministrativeAllocation();
    paid.setWeekDate(start);
    paid.setAmount(new BigDecimal("0.40"));
    when(allocations.findAtDate(1, next)).thenReturn(List.of(paid));
    var result = service.summary(1, next);
    assertEquals(new BigDecimal("1.60"), result.outstanding());
    assertEquals(new BigDecimal("0.60"), result.overdue());
  }

  @Test void coversOldestWeekFirstAndCreatesOnlyOneIncome() {
    enroll();
    when(contributions.findAll()).thenReturn(List.of(Contribution.builder().id(5).description("Administrativo").build()));
    when(cash.save(any())).thenAnswer(i -> i.getArgument(0));
    service.register(user, next, payment("1.50"));
    var captor = ArgumentCaptor.forClass(AdministrativeAllocation.class);
    verify(allocations, times(2)).save(captor.capture());
    assertEquals(List.of(start, next), captor.getAllValues().stream().map(AdministrativeAllocation::getWeekDate).toList());
    assertEquals(List.of(new BigDecimal("1.00"), new BigDecimal("0.50")),
      captor.getAllValues().stream().map(AdministrativeAllocation::getAmount).toList());
    verify(cash, times(1)).save(argThat(p -> p.getMonto().equals(new BigDecimal("1.50"))
      && p.getTipoPago() == TipoPagoEnum.ADMINISTRATIVO));
    verify(contributionPayments).save(any());
  }

  @Test void rejectsAdvanceWithoutWritingAnyIncome() {
    enroll();
    assertThrows(IllegalArgumentException.class, () -> service.register(user, start, payment("1.01")));
    verifyNoInteractions(cash, contributionPayments, history);
  }

  @Test void acceptsCollectionOnMondayForUpcomingWednesdayWithoutPayingBeyondIt() {
    enroll();
    service = new AdministrativeService(accounts, allocations, cash, contributions, contributionPayments, history,
      Clock.fixed(Instant.parse("2026-12-14T16:00:00Z"), ZoneId.of("America/Caracas")));
    var selected = LocalDate.of(2026,12,16);
    var previous = new AdministrativeAllocation();
    previous.setWeekDate(start);
    previous.setAmount(new BigDecimal("1.00"));
    var second = new AdministrativeAllocation();
    second.setWeekDate(next);
    second.setAmount(new BigDecimal("1.00"));
    when(allocations.findByUserId(1)).thenReturn(List.of(previous,second));
    when(contributions.findAll()).thenReturn(List.of(Contribution.builder().id(5).description("Administrativo").build()));
    when(cash.save(any())).thenAnswer(i -> i.getArgument(0));
    service.register(user,selected,payment("1.00"));
    verify(cash).save(argThat(p -> selected.equals(p.getFecha()) && p.getMonto().equals(new BigDecimal("1.00"))));
    verify(allocations).save(argThat(a -> a.getWeekDate().equals(selected) && a.getAmount().equals(new BigDecimal("1.00"))));
  }

  @Test void rejectsMissingRegistrationDate() {
    assertThrows(IllegalArgumentException.class, () -> service.register(user,null,payment("1")));
    verifyNoInteractions(accounts,allocations,cash);
  }

  @Test void refusesToPayAWeekAlreadyCoveredByALaterPayment() {
    enroll();
    var paid = new AdministrativeAllocation();
    paid.setWeekDate(start);
    paid.setAmount(new BigDecimal("1.00"));
    when(allocations.findByUserId(1)).thenReturn(List.of(paid));
    assertThrows(IllegalArgumentException.class, () -> service.register(user, start, payment("1")));
    verifyNoInteractions(cash);
  }

  @Test void reversalTargetsOnlyTheExactAdministrativeCashEntries() {
    service.reverse(List.of(
      Pago.builder().id(10L).tipoPago(TipoPagoEnum.ADMINISTRATIVO).build(),
      Pago.builder().id(11L).tipoPago(TipoPagoEnum.AHORRO).build()));
    verify(allocations).deleteByPago_IdIn(List.of(10L));
  }
}
