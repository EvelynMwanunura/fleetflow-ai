package com.fleetflow.backend;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Currency;
import java.util.Locale;

@Service
public class TripExpenseService {

    private final TripExpenseRepository expenseRepository;
    private final TripRepository tripRepository;
    private final TenantContext tenantContext;

    public TripExpenseService(
            TripExpenseRepository expenseRepository,
            TripRepository tripRepository,
            TenantContext tenantContext) {
        this.expenseRepository = expenseRepository;
        this.tripRepository = tripRepository;
        this.tenantContext = tenantContext;
    }

    @Transactional(readOnly = true)
    public Page<TripExpenseSummary> list(Long tripId, Pageable pageable) {
        Long tenantId = tenantContext.requireTenantId();
        Page<TripExpense> page;
        if (tripId == null) {
            page = expenseRepository.findAllByTenantId(tenantId, pageable);
        } else {
            requireTrip(tripId, tenantId);
            page = expenseRepository.findAllByTenantIdAndTripId(
                    tenantId,
                    tripId,
                    pageable);
        }
        return page.map(TripExpenseSummary::from);
    }

    @Transactional
    public TripExpenseSummary create(TripExpenseRequest request) {
        Long tenantId = tenantContext.requireTenantId();
        requireTrip(request.tripId(), tenantId);
        try {
            Currency.getInstance(request.currency());
        } catch (IllegalArgumentException exception) {
            throw new ResourceConflictException(
                    "Currency must be an ISO 4217 code.");
        }
        TripExpense expense = expenseRepository.save(new TripExpense(
                tenantId,
                request.tripId(),
                request.category().trim(),
                request.amount(),
                request.currency(),
                request.expenseDate(),
                normalize(request.documentKey()),
                normalize(request.notes())));
        return TripExpenseSummary.from(expense);
    }

    private void requireTrip(Long id, Long tenantId) {
        if (!tripRepository.existsByIdAndTenantId(id, tenantId)) {
            throw new ResourceNotFoundException("Trip not found.");
        }
    }

    private static String normalize(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
