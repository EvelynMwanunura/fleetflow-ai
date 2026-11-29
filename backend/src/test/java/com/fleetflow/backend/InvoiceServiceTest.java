package com.fleetflow.backend;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class InvoiceServiceTest {

    private static final Long TENANT_ID = 7L;
    private static final Long CUSTOMER_ID = 11L;
    private static final Long TRIP_ID = 19L;
    private static final Long REQUEST_ID = 23L;

    private InvoiceRepository invoiceRepository;
    private CustomerRepository customerRepository;
    private TripRepository tripRepository;
    private TransportRequestRepository requestRepository;
    private TenantContext tenantContext;
    private InvoiceService invoiceService;
    private Customer customer;
    private Trip trip;
    private TransportRequest transportRequest;

    @BeforeEach
    void setUp() {
        invoiceRepository = mock(InvoiceRepository.class);
        customerRepository = mock(CustomerRepository.class);
        tripRepository = mock(TripRepository.class);
        requestRepository = mock(TransportRequestRepository.class);
        tenantContext = mock(TenantContext.class);
        customer = mock(Customer.class);
        trip = mock(Trip.class);
        transportRequest = mock(TransportRequest.class);

        when(tenantContext.requireTenantId()).thenReturn(TENANT_ID);
        when(customer.getId()).thenReturn(CUSTOMER_ID);
        when(customer.isActive()).thenReturn(true);
        when(customerRepository.findByIdAndTenantId(CUSTOMER_ID, TENANT_ID))
                .thenReturn(Optional.of(customer));
        when(trip.getTransportRequestId()).thenReturn(REQUEST_ID);
        when(tripRepository.findByIdAndTenantId(TRIP_ID, TENANT_ID))
                .thenReturn(Optional.of(trip));
        when(requestRepository.findByIdAndTenantId(REQUEST_ID, TENANT_ID))
                .thenReturn(Optional.of(transportRequest));
        when(transportRequest.getCustomerId()).thenReturn(CUSTOMER_ID);
        when(invoiceRepository.saveAndFlush(any(Invoice.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        invoiceService = new InvoiceService(
                invoiceRepository,
                customerRepository,
                tripRepository,
                requestRepository,
                tenantContext);
    }

    @Test
    void createsInvoiceForTripBelongingToSelectedCustomer() {
        InvoiceSummary invoice = invoiceService.create(validRequest());

        assertNotNull(invoice);
        assertEquals(CUSTOMER_ID, invoice.customerId());
        assertEquals(TRIP_ID, invoice.tripId());
        verify(tripRepository).findByIdAndTenantId(TRIP_ID, TENANT_ID);
        verify(requestRepository).findByIdAndTenantId(REQUEST_ID, TENANT_ID);
    }

    @Test
    void rejectsTripAssociatedWithAnotherCustomer() {
        when(transportRequest.getCustomerId()).thenReturn(CUSTOMER_ID + 1);

        assertThrows(
                ResourceConflictException.class,
                () -> invoiceService.create(validRequest()));

        verify(invoiceRepository, never()).save(any(Invoice.class));
    }

    @Test
    void rejectsTripFromAnotherTenantAsNotFound() {
        when(tripRepository.findByIdAndTenantId(TRIP_ID, TENANT_ID))
                .thenReturn(Optional.empty());

        assertThrows(
                ResourceNotFoundException.class,
                () -> invoiceService.create(validRequest()));

        verify(tripRepository).findByIdAndTenantId(TRIP_ID, TENANT_ID);
        verify(requestRepository, never())
                .findByIdAndTenantId(any(), any());
        verify(invoiceRepository, never()).save(any(Invoice.class));
    }

    @Test
    void rejectsMissingTripAsNotFound() {
        when(tripRepository.findByIdAndTenantId(TRIP_ID, TENANT_ID))
                .thenReturn(Optional.empty());

        assertThrows(
                ResourceNotFoundException.class,
                () -> invoiceService.create(validRequest()));
    }

    @Test
    void rejectsCustomerFromAnotherTenantAsNotFound() {
        when(customerRepository.findByIdAndTenantId(CUSTOMER_ID, TENANT_ID))
                .thenReturn(Optional.empty());

        assertThrows(
                ResourceNotFoundException.class,
                () -> invoiceService.create(validRequest()));

        verify(tripRepository, never())
                .findByIdAndTenantId(any(), any());
    }

    @Test
    void invoiceNumberUniqueViolationBecomesConflict() {
        when(invoiceRepository.existsByTenantIdAndInvoiceNumber(
                TENANT_ID,
                "INV-TEST"))
                .thenReturn(false);
        when(invoiceRepository.saveAndFlush(any(Invoice.class)))
                .thenThrow(uniqueViolation("uq_invoices_tenant_number"));

        assertThrows(
                ResourceConflictException.class,
                () -> invoiceService.create(validRequest()));
    }

    @Test
    void unrelatedInvoiceIntegrityViolationIsRethrown() {
        DataIntegrityViolationException violation =
                new DataIntegrityViolationException(
                        "Database integrity violation",
                        new ConstraintViolationException(
                                "Database integrity violation",
                                new SQLException("Database integrity violation", "23514"),
                                "ck_invoices_amount"));
        when(invoiceRepository.saveAndFlush(any(Invoice.class)))
                .thenThrow(violation);

        DataIntegrityViolationException thrown = assertThrows(
                DataIntegrityViolationException.class,
                () -> invoiceService.create(validRequest()));

        assertEquals(violation, thrown);
    }

    private static InvoiceRequest validRequest() {
        return new InvoiceRequest(
                CUSTOMER_ID,
                TRIP_ID,
                "INV-TEST",
                BigDecimal.TEN,
                "USD",
                OffsetDateTime.now().minusMinutes(1),
                null);
    }

    private static DataIntegrityViolationException uniqueViolation(
            String constraintName) {
        return new DataIntegrityViolationException(
                "Database integrity violation",
                new ConstraintViolationException(
                        "Database integrity violation",
                        new SQLException("Database integrity violation", "23505"),
                        constraintName));
    }
}
