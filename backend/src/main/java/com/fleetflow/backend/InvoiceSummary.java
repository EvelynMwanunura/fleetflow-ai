package com.fleetflow.backend;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record InvoiceSummary(
        Long id,
        Long customerId,
        Long tripId,
        String invoiceNumber,
        BigDecimal amount,
        String currency,
        InvoiceStatus status,
        OffsetDateTime issuedAt,
        OffsetDateTime dueAt,
        OffsetDateTime paidAt) {

    static InvoiceSummary from(Invoice invoice) {
        return new InvoiceSummary(
                invoice.getId(),
                invoice.getCustomerId(),
                invoice.getTripId(),
                invoice.getInvoiceNumber(),
                invoice.getAmount(),
                invoice.getCurrency(),
                invoice.getStatus(),
                invoice.getIssuedAt(),
                invoice.getDueAt(),
                invoice.getPaidAt());
    }
}
