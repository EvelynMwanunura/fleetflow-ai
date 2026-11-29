package com.fleetflow.backend;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TripExpenseRepository
        extends JpaRepository<TripExpense, Long> {

    Page<TripExpense> findAllByTenantId(
            Long tenantId,
            Pageable pageable);

    Page<TripExpense> findAllByTenantIdAndTripId(
            Long tenantId,
            Long tripId,
            Pageable pageable);

    List<TripExpense> findAllByTenantIdAndTripId(
            Long tenantId,
            Long tripId);
}
