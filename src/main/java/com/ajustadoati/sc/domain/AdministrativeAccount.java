package com.ajustadoati.sc.domain;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDate;

@Entity
@Table(name = "administrative_account")
@Getter @Setter @NoArgsConstructor
public class AdministrativeAccount {
  @Id
  private Integer userId;
  @Column(nullable = false)
  private LocalDate startDate;
}
