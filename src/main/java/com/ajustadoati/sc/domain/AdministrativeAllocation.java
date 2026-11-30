package com.ajustadoati.sc.domain;

import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "administrative_allocation",
  uniqueConstraints = @UniqueConstraint(columnNames = {"pago_id", "week_date"}))
@Getter @Setter @NoArgsConstructor
public class AdministrativeAllocation {
  @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;
  @Column(nullable = false)
  private Integer userId;
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "pago_id", nullable = false)
  private Pago pago;
  @Column(nullable = false)
  private LocalDate weekDate;
  @Column(nullable = false, precision = 10, scale = 2)
  private BigDecimal amount;
}
