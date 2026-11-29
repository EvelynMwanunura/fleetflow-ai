package com.fleetflow.backend;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface FuelTransactionRepository
        extends JpaRepository<FuelTransaction, Long> {

    Page<FuelTransaction> findAllByTenantId(
            Long tenantId,
            Pageable pageable);

    Page<FuelTransaction> findAllByTenantIdAndVehicleId(
            Long tenantId,
            Long vehicleId,
            Pageable pageable);

    List<FuelTransaction> findAllByTenantIdAndVehicleIdOrderByOccurredAtAsc(
            Long tenantId,
            Long vehicleId);

    boolean existsByTenantIdAndVehicleId(Long tenantId, Long vehicleId);
}
