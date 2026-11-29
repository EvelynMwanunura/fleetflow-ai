package com.fleetflow.backend;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.Optional;

public interface TripRepository extends JpaRepository<Trip, Long> {

    Page<Trip> findAllByTenantId(Long tenantId, Pageable pageable);

    Optional<Trip> findByIdAndTenantId(Long id, Long tenantId);

    boolean existsByIdAndTenantId(Long id, Long tenantId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select trip from Trip trip "
            + "where trip.id = :id and trip.tenantId = :tenantId")
    Optional<Trip> findByIdAndTenantIdForUpdate(
            @Param("id") Long id,
            @Param("tenantId") Long tenantId);

    boolean existsByTenantIdAndDriverIdAndStatusIn(
            Long tenantId,
            Long driverId,
            Collection<TripStatus> statuses);

    boolean existsByTenantIdAndVehicleIdAndStatusIn(
            Long tenantId,
            Long vehicleId,
            Collection<TripStatus> statuses);

    boolean existsByTenantIdAndVehicleId(Long tenantId, Long vehicleId);
}
