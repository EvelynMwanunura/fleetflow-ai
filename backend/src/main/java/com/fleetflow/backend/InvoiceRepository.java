package com.fleetflow.backend;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface InvoiceRepository extends JpaRepository<Invoice, Long> {

    Page<Invoice> findAllByTenantId(Long tenantId, Pageable pageable);

    java.util.Optional<Invoice> findByIdAndTenantId(Long id, Long tenantId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select invoice from Invoice invoice "
            + "where invoice.id = :id and invoice.tenantId = :tenantId")
    java.util.Optional<Invoice> findByIdAndTenantIdForUpdate(
            @Param("id") Long id,
            @Param("tenantId") Long tenantId);

    boolean existsByTenantIdAndInvoiceNumber(
            Long tenantId,
            String invoiceNumber);

    List<Invoice> findAllByTenantIdAndTripIdAndStatusIn(
            Long tenantId,
            Long tripId,
            Collection<InvoiceStatus> statuses);
}
