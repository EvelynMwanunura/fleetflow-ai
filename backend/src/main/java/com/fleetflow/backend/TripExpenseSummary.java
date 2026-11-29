package com.fleetflow.backend;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record TripExpenseSummary(
        Long id,
        Long tripId,
        String category,
        BigDecimal amount,
        String currency,
        OffsetDateTime expenseDate,
        String documentKey,
        String notes) {

    static TripExpenseSummary from(TripExpense expense) {
        return new TripExpenseSummary(
                expense.getId(),
                expense.getTripId(),
                expense.getCategory(),
                expense.getAmount(),
                expense.getCurrency(),
                expense.getExpenseDate(),
                expense.getDocumentKey(),
                expense.getNotes());
    }
}
