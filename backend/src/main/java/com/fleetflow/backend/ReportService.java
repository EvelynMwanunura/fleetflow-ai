package com.fleetflow.backend;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.EnumSet;
import java.util.Map;
import java.util.TreeMap;

@Service
public class ReportService {

    private static final EnumSet<InvoiceStatus> REVENUE_STATUSES =
            EnumSet.of(
                    InvoiceStatus.ISSUED,
                    InvoiceStatus.PAID,
                    InvoiceStatus.OVERDUE);

    private final TripRepository tripRepository;
    private final TripExpenseRepository expenseRepository;
    private final InvoiceRepository invoiceRepository;
    private final TenantContext tenantContext;

    public ReportService(
            TripRepository tripRepository,
            TripExpenseRepository expenseRepository,
            InvoiceRepository invoiceRepository,
            TenantContext tenantContext) {
        this.tripRepository = tripRepository;
        this.expenseRepository = expenseRepository;
        this.invoiceRepository = invoiceRepository;
        this.tenantContext = tenantContext;
    }

    @Transactional(readOnly = true)
    public TripProfitabilitySummary tripProfitability(Long tripId) {
        Long tenantId = tenantContext.requireTenantId();
        if (!tripRepository.existsByIdAndTenantId(tripId, tenantId)) {
            throw new ResourceNotFoundException("Trip not found.");
        }

        Map<String, Totals> totalsByCurrency = new TreeMap<>();
        expenseRepository.findAllByTenantIdAndTripId(tenantId, tripId)
                .forEach(expense -> totalsByCurrency
                        .computeIfAbsent(expense.getCurrency(), key -> new Totals())
                        .expenses = totalsByCurrency
                        .get(expense.getCurrency()).expenses
                        .add(expense.getAmount()));
        invoiceRepository.findAllByTenantIdAndTripIdAndStatusIn(
                        tenantId,
                        tripId,
                        REVENUE_STATUSES)
                .forEach(invoice -> totalsByCurrency
                        .computeIfAbsent(invoice.getCurrency(), key -> new Totals())
                        .revenue = totalsByCurrency
                        .get(invoice.getCurrency()).revenue
                        .add(invoice.getAmount()));

        return new TripProfitabilitySummary(
                tripId,
                totalsByCurrency.entrySet().stream()
                        .map(entry -> new CurrencyProfitability(
                                entry.getKey(),
                                entry.getValue().revenue,
                                entry.getValue().expenses,
                                entry.getValue().revenue.subtract(
                                        entry.getValue().expenses)))
                        .toList());
    }

    private static final class Totals {
        private BigDecimal revenue = BigDecimal.ZERO;
        private BigDecimal expenses = BigDecimal.ZERO;
    }
}
