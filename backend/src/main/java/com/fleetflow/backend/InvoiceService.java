package com.fleetflow.backend;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Currency;

@Service
public class InvoiceService {

    private final InvoiceRepository invoiceRepository;
    private final CustomerRepository customerRepository;
    private final TripRepository tripRepository;
    private final TransportRequestRepository requestRepository;
    private final TenantContext tenantContext;

    public InvoiceService(
            InvoiceRepository invoiceRepository,
            CustomerRepository customerRepository,
            TripRepository tripRepository,
            TransportRequestRepository requestRepository,
            TenantContext tenantContext) {
        this.invoiceRepository = invoiceRepository;
        this.customerRepository = customerRepository;
        this.tripRepository = tripRepository;
        this.requestRepository = requestRepository;
        this.tenantContext = tenantContext;
    }

    @Transactional(readOnly = true)
    public Page<InvoiceSummary> list(Pageable pageable) {
        return invoiceRepository.findAllByTenantId(
                        tenantContext.requireTenantId(),
                        pageable)
                .map(InvoiceSummary::from);
    }

    @Transactional
    public InvoiceSummary create(InvoiceRequest request) {
        Long tenantId = tenantContext.requireTenantId();
        Customer customer = customerRepository
                .findByIdAndTenantId(request.customerId(), tenantId)
                .filter(Customer::isActive)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Active customer not found."));
        if (request.tripId() != null) {
            Trip trip = tripRepository.findByIdAndTenantId(
                            request.tripId(),
                            tenantId)
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Trip not found."));
            TransportRequest transportRequest =
                    requestRepository.findByIdAndTenantId(
                                    trip.getTransportRequestId(),
                                    tenantId)
                            .orElseThrow(() -> new ResourceNotFoundException(
                                    "Trip transport request not found."));
            if (!customer.getId().equals(transportRequest.getCustomerId())) {
                throw new ResourceConflictException(
                        "Invoice customer must match the trip's customer.");
            }
        }
        if (invoiceRepository.existsByTenantIdAndInvoiceNumber(
                tenantId,
                request.invoiceNumber().trim())) {
            throw new ResourceConflictException(
                    "Invoice number already exists.");
        }
        try {
            Currency.getInstance(request.currency());
        } catch (IllegalArgumentException exception) {
            throw new ResourceConflictException(
                    "Currency must be an ISO 4217 code.");
        }
        try {
            Invoice invoice = invoiceRepository.saveAndFlush(new Invoice(
                    tenantId,
                    request.customerId(),
                    request.tripId(),
                    request.invoiceNumber().trim(),
                    request.amount(),
                    request.currency(),
                    request.issuedAt(),
                    request.dueAt()));
            return InvoiceSummary.from(invoice);
        } catch (DataIntegrityViolationException exception) {
            if (DatabaseConstraintViolation.isUnique(
                    exception,
                    "uq_invoices_tenant_number")) {
                throw new ResourceConflictException(
                        "Invoice number already exists.");
            }
            throw exception;
        }
    }

    @Transactional
    public InvoiceSummary transition(Long id, InvoiceStatus newStatus) {
        Invoice invoice = invoiceRepository.findByIdAndTenantIdForUpdate(
                        id,
                        tenantContext.requireTenantId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Invoice not found."));
        boolean valid = switch (invoice.getStatus()) {
            case DRAFT -> newStatus == InvoiceStatus.ISSUED
                    || newStatus == InvoiceStatus.VOID;
            case ISSUED -> newStatus == InvoiceStatus.PAID
                    || newStatus == InvoiceStatus.OVERDUE
                    || newStatus == InvoiceStatus.VOID;
            case OVERDUE -> newStatus == InvoiceStatus.PAID
                    || newStatus == InvoiceStatus.VOID;
            case PAID, VOID -> false;
        };
        if (!valid) {
            throw new ResourceConflictException(
                    "Invalid invoice status transition.");
        }
        invoice.transitionTo(newStatus, OffsetDateTime.now(ZoneOffset.UTC));
        return InvoiceSummary.from(invoice);
    }
}
