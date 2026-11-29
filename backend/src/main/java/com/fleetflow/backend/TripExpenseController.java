package com.fleetflow.backend;

import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/finance/expenses")
public class TripExpenseController {

    private final TripExpenseService expenseService;

    public TripExpenseController(TripExpenseService expenseService) {
        this.expenseService = expenseService;
    }

    @GetMapping
    public Page<TripExpenseSummary> list(
            @RequestParam(required = false) Long tripId,
            Pageable pageable) {
        return expenseService.list(tripId, pageable);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TripExpenseSummary create(
            @Valid @RequestBody TripExpenseRequest request) {
        return expenseService.create(request);
    }
}
