package com.ajustadoati.sc.adapter.rest.dto.request;

import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;

public record PaymentReversalRequest(
        @NotNull(message = "User ID is required")
        Integer userId,
        
        @NotNull(message = "Date is required")
        LocalDate date,
        
        String reason
) {
}
