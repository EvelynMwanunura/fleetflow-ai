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
import java.util.Optional;

public interface MaintenanceRepository
        extends JpaRepository<MaintenanceRecord, Long> {

    Page<MaintenanceRecord> findAllByTenantIdAndVehicleId(
            Long tenantId,
            Long vehicleId,
            Pageable pageable);

    Page<MaintenanceRecord> findAllByTenantId(Long tenantId, Pageable pageable);

    Optional<MaintenanceRecord> findByIdAndTenantId(Long id, Long tenantId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select record from MaintenanceRecord record "
            + "where record.id = :id and record.tenantId = :tenantId")
    Optional<MaintenanceRecord> findByIdAndTenantIdForUpdate(
            @Param("id") Long id,
            @Param("tenantId") Long tenantId);

    boolean existsByTenantIdAndVehicleIdAndStatusIn(
            Long tenantId,
            Long vehicleId,
            Collection<MaintenanceStatus> statuses);

    boolean existsByTenantIdAndVehicleId(Long tenantId, Long vehicleId);

    List<MaintenanceRecord> findAllByTenantIdAndVehicleIdAndStatusIn(
            Long tenantId,
            Long vehicleId,
            Collection<MaintenanceStatus> statuses);
}
