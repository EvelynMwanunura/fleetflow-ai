package com.fleetflow.backend;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TransportRequestServiceTest {

    @Test
    void doesNotRecordHistoryForAnActorOutsideTheRequestTenant() {
        TransportRequestRepository requestRepository =
                mock(TransportRequestRepository.class);
        TransportRequestHistoryRepository historyRepository =
                mock(TransportRequestHistoryRepository.class);
        CustomerRepository customerRepository = mock(CustomerRepository.class);
        TenantContext tenantContext = mock(TenantContext.class);
        Customer customer = mock(Customer.class);
        ApplicationUser actor = mock(ApplicationUser.class);
        when(tenantContext.requireTenantId()).thenReturn(1L);
        when(tenantContext.requireCurrentUser()).thenReturn(actor);
        when(actor.getTenantId()).thenReturn(2L);
        when(customerRepository.findByIdAndTenantId(3L, 1L))
                .thenReturn(Optional.of(customer));
        when(customer.isActive()).thenReturn(true);
        when(customer.getId()).thenReturn(3L);
        when(requestRepository.saveAndFlush(any(TransportRequest.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        TransportRequestService service = new TransportRequestService(
                requestRepository,
                historyRepository,
                customerRepository,
                tenantContext);

        assertThrows(
                org.springframework.security.access.AccessDeniedException.class,
                () -> service.create(new TransportRequestRequest(
                        3L,
                        "Origin",
                        "Destination",
                        OffsetDateTime.now(ZoneOffset.UTC).plusDays(1),
                        "Cargo",
                        new BigDecimal("1.000"),
                        null)));
        verify(historyRepository, never())
                .save(any(TransportRequestHistory.class));
    }
}
