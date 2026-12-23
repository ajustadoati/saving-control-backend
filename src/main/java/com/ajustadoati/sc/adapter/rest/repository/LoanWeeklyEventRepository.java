package com.ajustadoati.sc.adapter.rest.repository;

import com.ajustadoati.sc.domain.LoanWeeklyEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface LoanWeeklyEventRepository extends JpaRepository<LoanWeeklyEvent,Long> {
  List<LoanWeeklyEvent> findByUserIdAndLoanTypeIdOrderByIdAsc(Integer userId,Integer typeId);
  Optional<LoanWeeklyEvent> findTopByUserIdAndLoanTypeIdOrderByIdDesc(Integer userId,Integer typeId);
}
