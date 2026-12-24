package com.ajustadoati.sc.application.service;

import com.ajustadoati.sc.adapter.rest.repository.LoanRepository;
import com.ajustadoati.sc.domain.Loan;
import com.ajustadoati.sc.domain.LoanType;
import com.ajustadoati.sc.domain.User;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class LoanServiceReadTest {
  @Mock LoanRepository loans;
  @Mock FundsService funds;
  @Mock LoanWeeklyDefaultsService defaults;
  @Mock BalanceHistoryService history;
  @InjectMocks LoanService service;

  private Loan loan(String balance) {
    var type=new LoanType();type.setLoanTypeId(2);type.setLoanTypeName("Préstamos2");
    return Loan.builder().loanId(10).user(User.builder().userId(7).numberId("123")
      .firstName("  Ana ").lastName(" Pérez ").build()).loanType(type)
      .loanAmount(new BigDecimal("300.00")).loanBalance(new BigDecimal(balance))
      .interestRate(BigDecimal.ONE).startDate(LocalDate.of(2026,12,1)).reason("Existing loan").build();
  }

  @Test void includesAssociateIdentityWithoutChangingAmountsOrFilteringExistingEndpoint() {
    var pending=loan("200.00");var paid=loan("0.00");paid.setLoanId(11);
    when(loans.findAll()).thenReturn(List.of(pending,paid));
    var result=service.getAllLoans();
    assertEquals(2,result.size());
    assertEquals("Ana Pérez",result.getFirst().getAssociateName());
    assertEquals(7,result.getFirst().getUserId());
    assertEquals("123",result.getFirst().getNumberId());
    assertEquals(pending.getLoanAmount(),result.getFirst().getLoanAmount());
    assertEquals(new BigDecimal("200.00"),result.getFirst().getLoanBalance());
    assertEquals(pending.getStartDate(),result.getFirst().getStartDate());
    assertEquals(pending.getInterestRate(),result.getFirst().getInterestRate());
    assertEquals(pending.getLoanBalance(),new BigDecimal("200.00"));
    assertEquals(new BigDecimal("0.00"),result.get(1).getLoanBalance());
    verify(loans).findAll();verifyNoMoreInteractions(loans);
    verifyNoInteractions(funds,defaults,history);
  }

  @Test void userQueryRemainsReadOnlyAndHandlesMissingSurname() {
    var pending=loan("200.00");pending.getUser().setLastName(null);
    when(loans.findByUser_UserId(7)).thenReturn(List.of(pending));
    assertEquals("Ana",service.getLoansByUser(7).getFirst().getAssociateName());
    verify(loans).findByUser_UserId(7);verifyNoMoreInteractions(loans);
    verifyNoInteractions(funds,defaults,history);
  }

  @Test void handlesMissingNamesWithoutChangingTheIdentifier() {
    var pending=loan("200.00");pending.getUser().setFirstName(null);pending.getUser().setLastName(" ");
    when(loans.findAll()).thenReturn(List.of(pending));
    var result=service.getAllLoans().getFirst();
    assertEquals("",result.getAssociateName());assertEquals("123",result.getNumberId());
    verifyNoInteractions(funds,defaults,history);
  }
}
