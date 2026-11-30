package com.ajustadoati.sc.application.service;

import com.ajustadoati.sc.adapter.rest.dto.request.PaymentDetail;
import com.ajustadoati.sc.adapter.rest.dto.response.AdministrativeSummary;
import com.ajustadoati.sc.adapter.rest.dto.response.AdministrativeSummary.Week;
import com.ajustadoati.sc.adapter.rest.repository.*;
import com.ajustadoati.sc.application.service.dto.enums.TipoPagoEnum;
import com.ajustadoati.sc.domain.*;
import com.ajustadoati.sc.domain.enums.TransactionType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.*;
import java.time.temporal.TemporalAdjusters;
import java.util.*;

@Service
@RequiredArgsConstructor
public class AdministrativeService {
  private static final BigDecimal QUOTA = new BigDecimal("1.00");
  private final AdministrativeAccountRepository accounts;
  private final AdministrativeAllocationRepository allocations;
  private final PagoRepository pagos;
  private final ContributionRepository contributions;
  private final ContributionPaymentRepository contributionPayments;
  private final BalanceHistoryService history;
  private final Clock administrativeClock;

  public boolean isTracked(Integer userId, LocalDate date) {
    return accounts.findById(userId).filter(a -> date != null && !date.isBefore(a.getStartDate())).isPresent();
  }

  @Transactional(readOnly = true)
  public AdministrativeSummary summary(Integer userId, LocalDate date) {
    var today = LocalDate.now(administrativeClock);
    var asOf = date == null || date.isAfter(today) ? today : date;
    var account = accounts.findById(userId);
    if (account.isEmpty() || asOf.isBefore(account.get().getStartDate())) {
      return new AdministrativeSummary(false, null, asOf, QUOTA, BigDecimal.ZERO, 0, BigDecimal.ZERO, List.of());
    }
    var weeks = weeks(account.get().getStartDate(), asOf, allocations.findAtDate(userId, asOf));
    var currentWednesday = asOf.with(TemporalAdjusters.previousOrSame(DayOfWeek.WEDNESDAY));
    var pending = weeks.stream().filter(w -> w.pending().signum() > 0).toList();
    return new AdministrativeSummary(true, account.get().getStartDate(), asOf, QUOTA,
      pending.stream().map(Week::pending).reduce(BigDecimal.ZERO, BigDecimal::add), pending.size(),
      pending.stream().filter(w -> w.date().isBefore(currentWednesday))
        .map(Week::pending).reduce(BigDecimal.ZERO, BigDecimal::add), weeks);
  }

  // Called from PaymentService inside the user-locked multipayment transaction.
  void register(User user, LocalDate date, PaymentDetail detail) {
    if (date == null || date.isAfter(LocalDate.now(administrativeClock))) {
      throw new IllegalArgumentException("Administrativo no permite pagos con fecha futura");
    }
    var account = accounts.findById(user.getUserId()).orElseThrow();
    var amount = detail.getAmount();
    if (amount == null || amount.signum() <= 0 || amount.stripTrailingZeros().scale() > 2) {
      throw new IllegalArgumentException("Indica un abono administrativo positivo con hasta dos decimales");
    }
    if (detail.getUserId() != null && !detail.getUserId().equals(user.getUserId())) {
      throw new IllegalArgumentException("El abono administrativo debe corresponder al socio seleccionado");
    }

    // Include later allocations too: backdating must never pay an already covered week twice.
    var pending = weeks(account.getStartDate(), date, allocations.findByUserId(user.getUserId()));
    var debt = pending.stream().map(Week::pending).reduce(BigDecimal.ZERO, BigDecimal::add);
    if (amount.compareTo(debt) > 0) {
      throw new IllegalArgumentException("El abono administrativo supera lo pendiente; no se permiten anticipos");
    }
    var contribution = resolveContribution(detail.getReferenceId());
    var pago = pagos.save(Pago.builder().cedula(user.getNumberId()).fecha(date)
      .tipoPago(TipoPagoEnum.ADMINISTRATIVO).monto(amount).build());
    var remaining = amount;
    for (var week : pending) {
      if (remaining.signum() == 0) break;
      if (week.pending().signum() <= 0) continue;
      var allocation = new AdministrativeAllocation();
      allocation.setUserId(user.getUserId());
      allocation.setPago(pago);
      allocation.setWeekDate(week.date());
      allocation.setAmount(remaining.min(week.pending()));
      allocations.save(allocation);
      remaining = remaining.subtract(allocation.getAmount());
    }
    contributionPayments.save(ContributionPayment.builder().user(user).contribution(contribution)
      .paymentDate(date).amount(amount).build());
    history.saveList(List.of(BalanceHistory.builder().user(user).transactionDate(date)
      .transactionType(TransactionType.ADMINISTRATIVE).amount(amount).description("Abono administrativo semanal").build()));
  }

  private Contribution resolveContribution(Integer referenceId) {
    if (referenceId != null) {
      var contribution = contributions.findById(referenceId)
        .orElseThrow(() -> new IllegalArgumentException("Administrativo no configurado"));
      if (!"Administrativo".equalsIgnoreCase(contribution.getDescription().trim())) {
        throw new IllegalArgumentException("El concepto seleccionado no es Administrativo");
      }
      return contribution;
    }
    return contributions.findAll().stream()
      .filter(c -> "Administrativo".equalsIgnoreCase(c.getDescription().trim())).findFirst()
      .orElseThrow(() -> new IllegalArgumentException("Configura el concepto Administrativo antes de cobrar"));
  }

  void reverse(List<Pago> cashPayments) {
    var ids = cashPayments.stream().filter(p -> p.getTipoPago() == TipoPagoEnum.ADMINISTRATIVO)
      .map(Pago::getId).toList();
    if (!ids.isEmpty()) allocations.deleteByPago_IdIn(ids);
  }

  static List<Week> weeks(LocalDate start, LocalDate asOf, List<AdministrativeAllocation> payments) {
    Map<LocalDate, BigDecimal> covered = new HashMap<>();
    payments.forEach(p -> covered.merge(p.getWeekDate(), p.getAmount(), BigDecimal::add));
    List<Week> result = new ArrayList<>();
    for (var date = start; !date.isAfter(asOf); date = date.plusWeeks(1)) {
      var paid = covered.getOrDefault(date, BigDecimal.ZERO).min(QUOTA);
      result.add(new Week(date, paid, QUOTA.subtract(paid)));
    }
    return result;
  }
}
