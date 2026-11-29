package com.fleetflow.backend;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface DeliveryRepository extends JpaRepository<Delivery, Long> {

    Optional<Delivery> findByIdAndTenantId(Long id, Long tenantId);

    Optional<Delivery> findByTripIdAndTenantId(Long tripId, Long tenantId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select delivery from Delivery delivery "
            + "where delivery.tripId = :tripId and delivery.tenantId = :tenantId")
    Optional<Delivery> findByTripIdAndTenantIdForUpdate(
            @Param("tripId") Long tripId,
            @Param("tenantId") Long tenantId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select delivery from Delivery delivery "
            + "where delivery.id = :id and delivery.tenantId = :tenantId")
    Optional<Delivery> findByIdAndTenantIdForUpdate(
            @Param("id") Long id,
            @Param("tenantId") Long tenantId);
}
