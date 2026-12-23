package com.ajustadoati.sc.domain;

import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;
import java.time.LocalDate;

@Entity @Table(name="loan_weekly_event")
@Getter @Setter @NoArgsConstructor
public class LoanWeeklyEvent {
  @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
  @Column(nullable=false) private Integer userId;
  @Column(nullable=false) private Integer loanTypeId;
  @Column(nullable=false) private LocalDate registrationDate;
  @ManyToOne(fetch=FetchType.LAZY) @JoinColumn(name="principal_pago_id") private Pago principalPago;
  @ManyToOne(fetch=FetchType.LAZY) @JoinColumn(name="interest_pago_id") private Pago interestPago;
  @Column(nullable=false,precision=18,scale=6) private BigDecimal creditBefore;
  @Column(nullable=false,precision=18,scale=6) private BigDecimal creditAfter;
  @Column(nullable=false,precision=14,scale=2) private BigDecimal principalCash;
  @Column(nullable=false,precision=14,scale=2) private BigDecimal interestCash;
}
