package com.ajustadoati.sc.domain;

import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name="loan_weekly_charge",uniqueConstraints=@UniqueConstraint(columnNames={"user_id","loan_type_id","week_date"}))
@Getter @Setter @NoArgsConstructor
public class LoanWeeklyCharge {
  @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
  @Column(nullable=false) private Integer userId;
  @Column(nullable=false) private Integer loanTypeId;
  @Column(nullable=false) private LocalDate weekDate;
  @Column(nullable=false,precision=14,scale=2) private BigDecimal openingBalance;
  @Column(nullable=false,precision=14,scale=2) private BigDecimal principalMinimum;
  @Column(nullable=false,precision=18,scale=6) private BigDecimal interestDue;
}
