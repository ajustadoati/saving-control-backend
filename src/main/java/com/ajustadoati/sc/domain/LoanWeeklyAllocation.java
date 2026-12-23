package com.ajustadoati.sc.domain;

import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;

@Entity @Table(name="loan_weekly_allocation")
@Getter @Setter @NoArgsConstructor
public class LoanWeeklyAllocation {
  @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
  @ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="event_id") private LoanWeeklyEvent event;
  @ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="charge_id") private LoanWeeklyCharge charge;
  @Column(nullable=false) private boolean principal;
  @Column(nullable=false,precision=18,scale=6) private BigDecimal amount;
}
