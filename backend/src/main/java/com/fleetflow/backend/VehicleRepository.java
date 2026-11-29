package com.fleetflow.backend;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface VehicleRepository extends JpaRepository<Vehicle, Long> {

    List<Vehicle> findAllByTenantId(Long tenantId);

    Optional<Vehicle> findByIdAndTenantId(Long id, Long tenantId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select vehicle from Vehicle vehicle "
            + "where vehicle.id = :id and vehicle.tenantId = :tenantId")
    Optional<Vehicle> findByIdAndTenantIdForUpdate(
            @Param("id") Long id,
            @Param("tenantId") Long tenantId);

    Optional<Vehicle> findByTenantIdAndRegistrationNumberIgnoreCase(
            Long tenantId,
            String registrationNumber);

    boolean existsByTenantIdAndRegistrationNumberIgnoreCase(
            Long tenantId,
            String registrationNumber);

}