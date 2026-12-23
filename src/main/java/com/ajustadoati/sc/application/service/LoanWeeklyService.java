package com.ajustadoati.sc.application.service;

import com.ajustadoati.sc.adapter.rest.dto.request.*;
import com.ajustadoati.sc.adapter.rest.dto.request.enums.PaymentTypeEnum;
import com.ajustadoati.sc.adapter.rest.dto.response.LoanWeeklySummary;
import com.ajustadoati.sc.adapter.rest.repository.*;
import com.ajustadoati.sc.application.service.dto.enums.TipoPagoEnum;
import com.ajustadoati.sc.application.service.enums.FundsType;
import com.ajustadoati.sc.domain.*;
import com.ajustadoati.sc.domain.enums.TransactionType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.*;
import java.time.*;
import java.time.temporal.TemporalAdjusters;
import java.util.*;

@Service @RequiredArgsConstructor
public class LoanWeeklyService {
  private static final BigDecimal ZERO=BigDecimal.ZERO;
  private final LoanWeeklyPolicy policy;
  private final LoanRepository loans;
  private final LoanPaymentRepository payments;
  private final LoanPaymentTypeRepository paymentTypes;
  private final LoanWeeklyChargeRepository charges;
  private final LoanWeeklyEventRepository events;
  private final LoanWeeklyAllocationRepository allocations;
  private final PagoRepository cash;
  private final FundsService funds;
  private final BalanceHistoryService history;
  private final LoanWeeklyDefaultsService defaults;
  private final Clock administrativeClock;

  public Integer type(PaymentTypeEnum kind) {
    return switch(kind) {
      case LOAN_PAYMENT,LOAN_INTEREST_PAYMENT -> 1;
      case LOAN_PAYMENT_EXTERNAL,LOAN_INTEREST_PAYMENT_EXTERNAL -> 2;
      default -> null;
    };
  }
  public boolean principal(PaymentTypeEnum kind) {
    return kind==PaymentTypeEnum.LOAN_PAYMENT||kind==PaymentTypeEnum.LOAN_PAYMENT_EXTERNAL;
  }
  public boolean handles(LocalDate date,PaymentTypeEnum kind) {
    return policy.active(date)&&type(kind)!=null;
  }

  @Transactional(readOnly=true)
  public LoanWeeklySummary summary(Integer userId,LocalDate selectedDate) {
    var date=selectedDate==null?LocalDate.now(administrativeClock):selectedDate;
    if(!policy.active(date)) return new LoanWeeklySummary(false,policy.startDate(),date,List.of());
    var all=loans.findByUser_UserId(userId);
    var posted=payments.findForUser(userId);
    List<LoanWeeklySummary.Account> accounts=new ArrayList<>();
    for(int type:List.of(1,2)) {
      rejectUntrackedPayments(type,posted);
      var account=project(userId,type,date,all,posted);
      if(account.balance.signum()>0||!account.weeks.isEmpty()||account.credit.signum()>0) accounts.add(account.response());
    }
    return new LoanWeeklySummary(true,policy.startDate(),date,accounts);
  }

  // Runs before any capital line in a multipayment, under the existing user write lock.
  void process(User user,LocalDate date,int type,List<PaymentDetail> details) {
    var principalLines=details.stream().filter(d->principal(d.getPaymentType())).toList();
    var interestLines=details.stream().filter(d->!principal(d.getPaymentType())).toList();
    if(principalLines.size()>1||interestLines.size()>1) throw invalid("Usa una linea de capital y otra de interes por tipo");
    if(details.stream().anyMatch(d->d.getReferenceId()!=null||d.getUserId()!=null&&!d.getUserId().equals(user.getUserId())))
      throw invalid("El control semanal utiliza el saldo conjunto del socio por tipo");
    var principal=amount(principalLines);
    var interest=amount(interestLines);
    var latest=events.findTopByUserIdAndLoanTypeIdOrderByIdDesc(user.getUserId(),type);
    if(latest.isPresent()&&date.isBefore(latest.get().getRegistrationDate()))
      throw invalid("Hay pagos posteriores de este tipo; revierte los posteriores antes de registrar una fecha anterior");

    var all=loans.findByUser_UserId(user.getUserId());
    var posted=payments.findForUser(user.getUserId());
    rejectUntrackedPayments(type,posted);
    var account=project(user.getUserId(),type,date,all,posted);
    if(principal.compareTo(account.balance)>0) throw invalid("El abono supera el capital pendiente");
    if(principal.signum()>0&&principal.compareTo(account.minimum)<0) throw invalid("El abono no alcanza el minimo de capital pendiente");
    if(interest.compareTo(account.suggested)>0) throw invalid("El interes supera el cobro pendiente, incluido el redondeo");
    if(principal.signum()==0&&interest.signum()==0) throw invalid("Indica un abono positivo");

    var event=new LoanWeeklyEvent();
    event.setUserId(user.getUserId());event.setLoanTypeId(type);event.setRegistrationDate(date);
    event.setCreditBefore(account.credit);event.setPrincipalCash(principal);event.setInterestCash(interest);
    var available=account.credit.add(interest);
    var applied=available.min(account.interest);
    event.setCreditAfter(available.subtract(applied));
    if(principal.signum()>0) event.setPrincipalPago(saveCash(user,date,principal,type==1?TipoPagoEnum.ABONO_CAPITAL:TipoPagoEnum.PRESTAMOS_2));
    if(interest.signum()>0) event.setInterestPago(saveCash(user,date,interest,type==1?TipoPagoEnum.ABONO_INTERES:TipoPagoEnum.INTERESES_2));
    event=events.save(event);

    var principalForWeeks=principal;
    for(var week:account.weeks) {
      var charge=week.charge;
      if(charge.getId()==null) charge=charges.save(charge);
      var usedPrincipal=principalForWeeks.min(week.principalPending);
      if(usedPrincipal.signum()>0) {
        allocate(event,charge,true,usedPrincipal);
        principalForWeeks=principalForWeeks.subtract(usedPrincipal);
      }
      var usedInterest=applied.min(week.interestPending);
      if(usedInterest.signum()>0) {
        allocate(event,charge,false,usedInterest);
        applied=applied.subtract(usedInterest);
      }
    }
    var eligible=all.stream().filter(l->l.getLoanType().getLoanTypeId()==type&&!l.getStartDate().isAfter(date))
      .sorted(Comparator.comparing(Loan::getStartDate).thenComparing(Loan::getLoanId)).toList();
    var remaining=principal;
    for(var loan:eligible) {
      if(remaining.signum()==0) break;
      var value=remaining.min(loan.getLoanBalance().max(ZERO));
      if(value.signum()>0) {postLoanPayment(event,loan,date,value,1);remaining=remaining.subtract(value);}
    }
    if(remaining.signum()!=0) throw new IllegalStateException("Capital cambio durante el registro");
    if(interest.signum()>0) {
      var target=eligible.stream().filter(l->l.getLoanBalance().signum()>0).findFirst()
        .orElseGet(()->eligible.stream().findFirst().orElseThrow());
      postLoanPayment(event,target,date,interest,2);
    }
    // One actual cash inflow. Applying previously received credit never creates cash.
    funds.saveFunds(principal.add(interest),FundsType.ADD);
    defaults.synchronize(user,type);
  }

  private Projection project(Integer userId,int type,LocalDate date,List<Loan> all,List<LoanPayment> posted) {
    var applicable=all.stream().filter(l->l.getLoanType().getLoanTypeId()==type).toList();
    var stored=new HashMap<LocalDate,LoanWeeklyCharge>();
    charges.findByUserIdAndLoanTypeIdOrderByWeekDateAsc(userId,type).forEach(c->stored.put(c.getWeekDate(),c));
    var paid=allocations.findForAccount(userId,type).stream()
      .filter(a->!a.getEvent().getRegistrationDate().isAfter(date)).toList();
    List<WeekState> weeks=new ArrayList<>();
    var lastWednesday=date.with(TemporalAdjusters.previousOrSame(DayOfWeek.WEDNESDAY));
    for(var day=policy.startDate();!day.isAfter(lastWednesday);day=day.plusWeeks(1)) {
      var charge=stored.get(day);
      if(charge==null) {
        var base=balanceAt(applicable,posted,day,true);
        if(base.signum()==0) continue;
        charge=new LoanWeeklyCharge();
        charge.setUserId(userId);charge.setLoanTypeId(type);charge.setWeekDate(day);
        charge.setOpeningBalance(base);
        charge.setPrincipalMinimum(minimum(base,type));
        charge.setInterestDue(base.multiply(policy.interestRate(type)));
      }
      var key=charge.getWeekDate();
      var principalPaid=paid.stream().filter(a->a.isPrincipal()&&a.getCharge().getWeekDate().equals(key))
        .map(LoanWeeklyAllocation::getAmount).reduce(ZERO,BigDecimal::add);
      var interestPaid=paid.stream().filter(a->!a.isPrincipal()&&a.getCharge().getWeekDate().equals(key))
        .map(LoanWeeklyAllocation::getAmount).reduce(ZERO,BigDecimal::add);
      weeks.add(new WeekState(charge,charge.getPrincipalMinimum().subtract(principalPaid).max(ZERO),
        charge.getInterestDue().subtract(interestPaid).max(ZERO)));
    }
    var balance=balanceAt(applicable,posted,date,false);
    var minimum=weeks.stream().map(w->w.principalPending).reduce(ZERO,BigDecimal::add).min(balance);
    var interest=weeks.stream().map(w->w.interestPending).reduce(ZERO,BigDecimal::add);
    var credit=events.findByUserIdAndLoanTypeIdOrderByIdAsc(userId,type).stream()
      .filter(e->!e.getRegistrationDate().isAfter(date)).reduce((first,last)->last)
      .map(LoanWeeklyEvent::getCreditAfter).orElse(ZERO);
    var used=credit.min(interest);
    return new Projection(type,balance,minimum,interest,credit,used,
      interest.subtract(used).setScale(0,RoundingMode.CEILING),weeks);
  }

  private BigDecimal balanceAt(List<Loan> account,List<LoanPayment> posted,LocalDate date,boolean beforeDay) {
    return account.stream().filter(l->!l.getStartDate().isAfter(date)).map(l->l.getLoanBalance().add(
      posted.stream().filter(p->p.getLoan().getLoanId().equals(l.getLoanId())&&p.getPaymentType().getLoanPaymentTypeId()==1
        && (beforeDay?!p.getPaymentDate().isBefore(date):p.getPaymentDate().isAfter(date)))
      .map(LoanPayment::getAmount).reduce(ZERO,BigDecimal::add))).reduce(ZERO,BigDecimal::add).max(ZERO);
  }
  private BigDecimal minimum(BigDecimal base,int type) {
    return base.multiply(policy.principalRate(type)).setScale(2,RoundingMode.HALF_UP).max(new BigDecimal("0.01")).min(base);
  }
  private void rejectUntrackedPayments(int type,List<LoanPayment> posted) {
    if(posted.stream().anyMatch(p->p.getLoan().getLoanType().getLoanTypeId()==type
      &&!p.getPaymentDate().isBefore(policy.startDate())&&p.getWeeklyEvent()==null))
      throw invalid("Existen pagos desde el inicio sin control semanal; concilia esos pagos antes de cobrar");
  }
  private BigDecimal amount(List<PaymentDetail> details) {
    if(details.isEmpty()) return ZERO;
    var value=details.getFirst().getAmount();
    if(value==null||value.signum()<=0||value.stripTrailingZeros().scale()>2)
      throw invalid("Los abonos deben ser positivos y tener hasta dos decimales");
    return value;
  }
  private Pago saveCash(User user,LocalDate date,BigDecimal amount,TipoPagoEnum kind) {
    return cash.save(Pago.builder().cedula(user.getNumberId()).fecha(date).monto(amount).tipoPago(kind).build());
  }
  private void allocate(LoanWeeklyEvent event,LoanWeeklyCharge charge,boolean principal,BigDecimal amount) {
    var allocation=new LoanWeeklyAllocation();
    allocation.setEvent(event);allocation.setCharge(charge);allocation.setPrincipal(principal);allocation.setAmount(amount);
    allocations.save(allocation);
  }
  private void postLoanPayment(LoanWeeklyEvent event,Loan loan,LocalDate date,BigDecimal amount,int type) {
    if(type==1) {loan.setLoanBalance(loan.getLoanBalance().subtract(amount));loans.save(loan);}
    payments.save(LoanPayment.builder().loan(loan).weeklyEvent(event).paymentDate(date).amount(amount)
      .paymentType(paymentTypes.findById(type).orElseThrow()).build());
    history.saveList(List.of(BalanceHistory.builder().user(loan.getUser()).transactionDate(date).amount(amount)
      .transactionType(type==1?TransactionType.LOAN_PAYMENT:TransactionType.LOAN_INTEREST_PAYMENT)
      .description("Abono semanal de prestamo").build()));
  }

  public Set<Long> cashIdsForReversal(User user,List<Pago> cashPayments) {
    Set<Long> ids=new HashSet<>();
    var batch=new HashSet<>(cashPayments.stream().map(Pago::getId).toList());
    for(int type:List.of(1,2)) {
      var account=events.findByUserIdAndLoanTypeIdOrderByIdAsc(user.getUserId(),type);
      var selected=account.stream().filter(e->belongs(e,batch)).toList();
      if(selected.isEmpty()) continue;
      if(!belongs(account.getLast(),batch)) throw invalid("Revierte primero los pagos posteriores de P"+type+" para conservar el credito");
      for(var event:selected) {
        if(event.getPrincipalPago()!=null) ids.add(event.getPrincipalPago().getId());
        if(event.getInterestPago()!=null) ids.add(event.getInterestPago().getId());
      }
    }
    return ids;
  }
  void reverse(User user,List<Pago> cashPayments) {
    var batch=new HashSet<>(cashPayments.stream().map(Pago::getId).toList());
    for(int type:List.of(1,2)) {
      var selected=events.findByUserIdAndLoanTypeIdOrderByIdAsc(user.getUserId(),type).stream()
        .filter(e->belongs(e,batch)).toList();
      if(selected.isEmpty()) continue;
      for(var event:selected) {allocations.deleteByEvent_Id(event.getId());events.delete(event);}
      allocations.flush();events.flush();
      for(var charge:charges.findByUserIdAndLoanTypeIdOrderByWeekDateAsc(user.getUserId(),type)) {
        if(!allocations.existsByCharge_Id(charge.getId())) charges.delete(charge);
      }
      defaults.synchronize(user,type);
    }
  }
  private boolean belongs(LoanWeeklyEvent event,Set<Long> ids) {
    return event.getPrincipalPago()!=null&&ids.contains(event.getPrincipalPago().getId())
      ||event.getInterestPago()!=null&&ids.contains(event.getInterestPago().getId());
  }
  private IllegalArgumentException invalid(String message) { return new IllegalArgumentException(message); }
  private record WeekState(LoanWeeklyCharge charge,BigDecimal principalPending,BigDecimal interestPending) {}
  private record Projection(int type,BigDecimal balance,BigDecimal minimum,BigDecimal interest,BigDecimal credit,
      BigDecimal used,BigDecimal suggested,List<WeekState> weeks) {
    LoanWeeklySummary.Account response() {
      return new LoanWeeklySummary.Account(type,"P"+type,balance,minimum,interest,credit,used,suggested,
        new BigDecimal(type==1?"0.02":"0.04"),new BigDecimal(type==1?"0.005":"0.01"),
        weeks.stream().map(w->new LoanWeeklySummary.Week(w.charge.getWeekDate(),w.charge.getOpeningBalance(),
          w.charge.getPrincipalMinimum(),w.principalPending,w.charge.getInterestDue(),w.interestPending)).toList());
    }
  }
}
