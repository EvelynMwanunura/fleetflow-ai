package com.fleetflow.backend;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface TransportRequestRepository
        extends JpaRepository<TransportRequest, Long> {

    Page<TransportRequest> findAllByTenantId(
            Long tenantId,
            Pageable pageable);

    Page<TransportRequest> findAllByTenantIdAndStatus(
            Long tenantId,
            TransportRequestStatus status,
            Pageable pageable);

    Optional<TransportRequest> findByIdAndTenantId(Long id, Long tenantId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select request from TransportRequest request "
            + "where request.id = :id and request.tenantId = :tenantId")
    Optional<TransportRequest> findByIdAndTenantIdForUpdate(
            @Param("id") Long id,
            @Param("tenantId") Long tenantId);
}
