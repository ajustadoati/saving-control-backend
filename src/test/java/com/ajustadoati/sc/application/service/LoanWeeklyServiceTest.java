package com.ajustadoati.sc.application.service;

import com.ajustadoati.sc.adapter.rest.dto.request.PaymentDetail;
import com.ajustadoati.sc.adapter.rest.dto.request.enums.PaymentTypeEnum;
import com.ajustadoati.sc.adapter.rest.repository.*;
import com.ajustadoati.sc.application.service.dto.enums.TipoPagoEnum;
import com.ajustadoati.sc.domain.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import java.math.*;
import java.time.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class) @MockitoSettings(strictness=Strictness.LENIENT)
class LoanWeeklyServiceTest {
  @Mock LoanRepository loans;
  @Mock LoanPaymentRepository payments;
  @Mock LoanPaymentTypeRepository paymentTypes;
  @Mock LoanWeeklyChargeRepository charges;
  @Mock LoanWeeklyEventRepository events;
  @Mock LoanWeeklyAllocationRepository allocations;
  @Mock PagoRepository cash;
  @Mock FundsService funds;
  @Mock BalanceHistoryService history;
  @Mock LoanWeeklyDefaultsService defaults;
  LoanWeeklyService service;
  final User user=User.builder().userId(1).numberId("synthetic").build();
  final LocalDate opening=LocalDate.of(2026,12,23);
  final List<Loan> debt=new ArrayList<>();
  final List<LoanPayment> posted=new ArrayList<>();
  final List<LoanWeeklyCharge> snapshots=new ArrayList<>();
  final List<LoanWeeklyEvent> ledger=new ArrayList<>();
  final List<LoanWeeklyAllocation> applied=new ArrayList<>();
  final List<Pago> receipts=new ArrayList<>();

  @BeforeEach void setup() {
    service=new LoanWeeklyService(new LoanWeeklyPolicy("2026-12-23"),loans,payments,paymentTypes,
      charges,events,allocations,cash,funds,history,defaults,Clock.fixed(Instant.parse("2026-12-17T16:00:00Z"),ZoneOffset.UTC));
    when(loans.findByUser_UserId(1)).thenAnswer(i->debt);
    when(payments.findForUser(1)).thenAnswer(i->posted);
    when(payments.save(any())).thenAnswer(i->{var p=i.<LoanPayment>getArgument(0);p.setPaymentId(posted.size()+1);posted.add(p);return p;});
    when(charges.findByUserIdAndLoanTypeIdOrderByWeekDateAsc(eq(1),anyInt())).thenAnswer(i->snapshots.stream().filter(c->c.getLoanTypeId().equals(i.getArgument(1))).toList());
    when(charges.save(any())).thenAnswer(i->{var c=i.<LoanWeeklyCharge>getArgument(0);c.setId((long)snapshots.size()+1);snapshots.add(c);return c;});
    when(events.findByUserIdAndLoanTypeIdOrderByIdAsc(eq(1),anyInt())).thenAnswer(i->ledger.stream().filter(e->e.getLoanTypeId().equals(i.getArgument(1))).toList());
    when(events.findTopByUserIdAndLoanTypeIdOrderByIdDesc(eq(1),anyInt())).thenAnswer(i->ledger.stream().filter(e->e.getLoanTypeId().equals(i.getArgument(1))).reduce((a,b)->b));
    when(events.save(any())).thenAnswer(i->{var e=i.<LoanWeeklyEvent>getArgument(0);e.setId((long)ledger.size()+1);ledger.add(e);return e;});
    when(allocations.findForAccount(eq(1),anyInt())).thenAnswer(i->applied.stream().filter(a->a.getEvent().getLoanTypeId().equals(i.getArgument(1))).toList());
    when(allocations.save(any())).thenAnswer(i->{var a=i.<LoanWeeklyAllocation>getArgument(0);applied.add(a);return a;});
    when(allocations.existsByCharge_Id(anyLong())).thenAnswer(i->applied.stream().anyMatch(a->a.getCharge().getId().equals(i.getArgument(0))));
    doAnswer(i->{long id=i.getArgument(0);applied.removeIf(a->a.getEvent().getId()==id);return null;}).when(allocations).deleteByEvent_Id(anyLong());
    doAnswer(i->{ledger.remove(i.getArgument(0));return null;}).when(events).delete(any());
    doAnswer(i->{snapshots.remove(i.getArgument(0));return null;}).when(charges).delete(any());
    when(cash.save(any())).thenAnswer(i->{var p=i.<Pago>getArgument(0);p.setId((long)receipts.size()+1);receipts.add(p);return p;});
    when(paymentTypes.findById(anyInt())).thenAnswer(i->{var t=new LoanPaymentType();t.setLoanPaymentTypeId(i.getArgument(0));return Optional.of(t);});
  }
  Loan add(int id,int type,String balance,LocalDate date) {
    var t=new LoanType();t.setLoanTypeId(type);
    var l=Loan.builder().loanId(id).loanType(t).user(user).loanAmount(new BigDecimal(balance))
      .loanBalance(new BigDecimal(balance)).startDate(date).build();debt.add(l);return l;
  }
  PaymentDetail detail(PaymentTypeEnum type,String amount) {
    var d=new PaymentDetail();d.setPaymentType(type);d.setAmount(new BigDecimal(amount));return d;
  }
  List<PaymentDetail> pair(String principal,String interest) {
    var result=new ArrayList<PaymentDetail>();
    if(interest!=null) result.add(detail(PaymentTypeEnum.LOAN_INTEREST_PAYMENT,interest));
    if(principal!=null) result.add(detail(PaymentTypeEnum.LOAN_PAYMENT,principal));
    return result;
  }
  void money(String expected,BigDecimal actual) {assertEquals(0,new BigDecimal(expected).compareTo(actual));}

  @Test void startsAtCutoffAndLeavesExistingPaymentsUntouched() {
    add(1,1,"1230",opening.minusYears(1));
    assertFalse(service.summary(1,opening.minusDays(1)).enabled());
    assertTrue(receipts.isEmpty());
    assertTrue(ledger.isEmpty());
    money("1230",debt.getFirst().getLoanBalance());
  }

  @Test void totalsByTypeAndUsesDifferentRatesWithoutIncludingExternal() {
    add(1,1,"1000",opening.minusDays(7));add(2,1,"230",opening.minusDays(1));
    add(3,2,"1000",opening);add(4,3,"999",opening);
    var accounts=service.summary(1,opening).accounts();
    assertEquals(2,accounts.size());
    money("1230",accounts.get(0).balance());money("24.60",accounts.get(0).principalMinimum());
    money("6.15",accounts.get(0).interestDue());money("7",accounts.get(0).interestSuggested());
    money("40",accounts.get(1).principalMinimum());money("10",accounts.get(1).interestSuggested());
  }

  @Test void preservesPreAbonoBaseAndCarriesOnlyInterestRoundingToNextWeek() {
    add(1,1,"1000",opening.minusDays(7));add(2,1,"230",opening.minusDays(1));
    service.process(user,opening,1,pair("24.60","7"));
    money("975.40",debt.get(0).getLoanBalance());money("230",debt.get(1).getLoanBalance());
    money("0.85",ledger.getFirst().getCreditAfter());
    money("1230",snapshots.getFirst().getOpeningBalance());
    assertEquals(2,receipts.size());
    assertEquals(TipoPagoEnum.ABONO_INTERES,receipts.getLast().getTipoPago());
    assertTrue(posted.stream().allMatch(p->p.getPaymentDate().equals(opening)));
    verify(funds).saveFunds(new BigDecimal("31.60"),com.ajustadoati.sc.application.service.enums.FundsType.ADD);
    var next=service.summary(1,opening.plusWeeks(1)).accounts().getFirst();
    money("1205.40",next.balance());money("24.11",next.principalMinimum());
    money("6.027",next.interestDue());money("0.85",next.creditUsed());money("6",next.interestSuggested());
    service.process(user,opening.plusWeeks(1),1,pair("24.11","6"));
    money("0.823",ledger.getLast().getCreditAfter());
    money("6",receipts.getLast().getMonto());
  }

  @Test void capitalOverpaymentIsNotRepeatedOnEveryLoan() {
    add(1,1,"80",opening.minusDays(7));add(2,1,"120",opening.minusDays(1));
    service.process(user,opening,1,pair("100","1"));
    money("0",debt.get(0).getLoanBalance());money("100",debt.get(1).getLoanBalance());
    money("100",posted.stream().filter(p->p.getPaymentType().getLoanPaymentTypeId()==1).map(LoanPayment::getAmount).reduce(BigDecimal.ZERO,BigDecimal::add));
  }

  @Test void rejectsUnderMinimumOverBalanceAndInterestBeyondCeilingBeforeWriting() {
    add(1,1,"1230",opening);
    assertThrows(IllegalArgumentException.class,()->service.process(user,opening,1,pair("24.59","7")));
    assertThrows(IllegalArgumentException.class,()->service.process(user,opening,1,pair("1231","7")));
    assertThrows(IllegalArgumentException.class,()->service.process(user,opening,1,pair("24.60","8")));
    assertTrue(receipts.isEmpty());assertTrue(ledger.isEmpty());verifyNoInteractions(funds);
  }

  @Test void supportsPartialInterestWithoutInventingCredit() {
    add(1,1,"1230",opening);
    service.process(user,opening,1,pair(null,"2"));
    money("0",ledger.getFirst().getCreditAfter());
    var current=service.summary(1,opening).accounts().getFirst();
    money("4.15",current.interestDue());money("5",current.interestSuggested());
    money("24.60",current.principalMinimum());
  }

  @Test void missedWeeksUseTheirOwnBaseAndNoChargesBeforeCutoff() {
    add(1,1,"1230",opening.minusYears(1));
    var next=service.summary(1,opening.plusWeeks(1)).accounts().getFirst();
    assertEquals(2,next.weeks().size());money("49.20",next.principalMinimum());money("12.30",next.interestDue());money("13",next.interestSuggested());
  }

  @Test void closedLoanRetainsCreditAndCanApplyItWithoutNewInterestIncome() {
    add(1,1,"1230",opening);
    service.process(user,opening,1,pair("1230","7"));
    add(2,1,"100",opening.plusWeeks(1));
    var next=service.summary(1,opening.plusWeeks(1)).accounts().getFirst();
    money("0.50",next.creditUsed());money("0",next.interestSuggested());
    int before=receipts.size();
    service.process(user,opening.plusWeeks(1),1,pair("2",null));
    assertEquals(before+1,receipts.size());assertEquals(TipoPagoEnum.ABONO_CAPITAL,receipts.getLast().getTipoPago());
    assertNull(ledger.getLast().getInterestPago());money("0.35",ledger.getLast().getCreditAfter());
  }

  @Test void refusesBackdatingAndReversingEarlierCreditWhenLaterPaymentDependsOnIt() {
    add(1,1,"1230",opening);
    service.process(user,opening,1,pair("24.60","7"));
    var first=List.copyOf(receipts);
    service.process(user,opening.plusWeeks(1),1,pair("24.11","6"));
    assertThrows(IllegalArgumentException.class,()->service.cashIdsForReversal(user,first));
    assertThrows(IllegalArgumentException.class,()->service.process(user,opening.plusDays(1),1,pair("1",null)));
  }

  @Test void snapshotRemainsFixedWhenNewLoanIsAddedAfterThatWeekWasPaid() {
    add(1,1,"1000",opening);
    service.process(user,opening,1,pair("20","5"));
    add(2,1,"100",opening);
    var current=service.summary(1,opening).accounts().getFirst();
    money("1000",current.weeks().getFirst().openingBalance());
    money("0",current.interestSuggested());
    money("1080",service.summary(1,opening.plusWeeks(1)).accounts().getFirst().balance());
  }

  @Test void beforeStartDateDoesNotQueryOrChangeLedger() {
    service=new LoanWeeklyService(new LoanWeeklyPolicy("2026-12-23"),loans,payments,paymentTypes,
      charges,events,allocations,cash,funds,history,defaults,Clock.systemUTC());
    assertFalse(service.summary(1,opening.minusDays(1)).enabled());
    verifyNoInteractions(loans,payments,events,charges,cash,funds);
  }
}
