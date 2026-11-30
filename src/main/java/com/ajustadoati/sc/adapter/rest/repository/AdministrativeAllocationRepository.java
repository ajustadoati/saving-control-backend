package com.ajustadoati.sc.adapter.rest.repository;

import com.ajustadoati.sc.domain.AdministrativeAllocation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

public interface AdministrativeAllocationRepository extends JpaRepository<AdministrativeAllocation, Long> {
  List<AdministrativeAllocation> findByUserId(Integer userId);

  @Query("select a from AdministrativeAllocation a where a.userId = :userId and a.pago.fecha <= :date")
  List<AdministrativeAllocation> findAtDate(@Param("userId") Integer userId, @Param("date") LocalDate date);

  void deleteByPago_IdIn(Collection<Long> ids);
}
