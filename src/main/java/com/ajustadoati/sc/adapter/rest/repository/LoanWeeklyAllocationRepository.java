package com.ajustadoati.sc.adapter.rest.repository;

import com.ajustadoati.sc.domain.LoanWeeklyAllocation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;

public interface LoanWeeklyAllocationRepository extends JpaRepository<LoanWeeklyAllocation,Long> {
  @Query("select a from LoanWeeklyAllocation a where a.event.userId=:userId and a.event.loanTypeId=:typeId")
  List<LoanWeeklyAllocation> findForAccount(@Param("userId") Integer userId,@Param("typeId") Integer typeId);
  void deleteByEvent_Id(Long id);
  boolean existsByCharge_Id(Long id);
}
