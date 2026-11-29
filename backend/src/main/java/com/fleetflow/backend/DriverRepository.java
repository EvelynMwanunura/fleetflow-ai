package com.fleetflow.backend;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface DriverRepository extends JpaRepository<Driver, Long> {

    Page<Driver> findAllByTenantId(Long tenantId, Pageable pageable);

    Page<Driver> findAllByTenantIdAndStatus(
            Long tenantId,
            String status,
            Pageable pageable);

    Optional<Driver> findByIdAndTenantId(Long id, Long tenantId);

    boolean existsByTenantIdAndLicenceNumber(
            Long tenantId,
            String licenceNumber);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select driver from Driver driver "
            + "where driver.id = :id and driver.tenantId = :tenantId")
    Optional<Driver> findByIdAndTenantIdForUpdate(
            @Param("id") Long id,
            @Param("tenantId") Long tenantId);
}
