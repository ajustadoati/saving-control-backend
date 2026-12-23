package com.ajustadoati.sc.adapter.rest.repository;

import com.ajustadoati.sc.domain.LoanWeeklyCharge;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface LoanWeeklyChargeRepository extends JpaRepository<LoanWeeklyCharge,Long> {
  List<LoanWeeklyCharge> findByUserIdAndLoanTypeIdOrderByWeekDateAsc(Integer userId,Integer typeId);
}
