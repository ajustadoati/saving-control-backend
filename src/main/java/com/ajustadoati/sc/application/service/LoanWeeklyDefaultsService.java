package com.ajustadoati.sc.application.service;

import com.ajustadoati.sc.adapter.rest.repository.*;
import com.ajustadoati.sc.domain.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import java.math.*;
import java.util.List;

@Service @RequiredArgsConstructor
public class LoanWeeklyDefaultsService {
  private final LoanWeeklyPolicy policy;
  private final LoanRepository loans;
  private final DefaultPaymentRepository defaults;
  private final LoanWeeklyEventRepository events;

  public void synchronize(User user,int type) {
    if (!policy.supports(type)) return;
    var balance=loans.findByUser_UserId(user.getUserId()).stream()
      .filter(l->l.getLoanType().getLoanTypeId()==type)
      .map(Loan::getLoanBalance).reduce(BigDecimal.ZERO,BigDecimal::add).max(BigDecimal.ZERO);
    var principal=balance.signum()==0?BigDecimal.ZERO:balance.multiply(policy.principalRate(type))
      .setScale(2,RoundingMode.HALF_UP).max(new BigDecimal("0.01")).min(balance);
    upsert(user,type==1?"Abono a préstamo":"Abono préstamos 2",principal);
    var credit=events.findTopByUserIdAndLoanTypeIdOrderByIdDesc(user.getUserId(),type)
      .map(LoanWeeklyEvent::getCreditAfter).orElse(BigDecimal.ZERO);
    upsert(user,type==1?"Interés de préstamo":"Interés préstamos 2",
      balance.multiply(policy.interestRate(type)).subtract(credit).max(BigDecimal.ZERO).setScale(0,RoundingMode.CEILING));
  }

  private void upsert(User user,String name,BigDecimal amount) {
    var matches=defaults.findByUser_UserId(user.getUserId()).stream()
      .filter(d->name.equalsIgnoreCase(d.getPaymentName().trim())).toList();
    if(matches.isEmpty()) {
      if(amount.signum()>0) defaults.save(DefaultPayment.builder().user(user).paymentName(name).amount(amount).build());
    } else {
      // Keep IDs/configuration history; the payment form replaces duplicate legacy lines.
      matches.forEach(d->{d.setAmount(amount);defaults.save(d);});
    }
  }
}
