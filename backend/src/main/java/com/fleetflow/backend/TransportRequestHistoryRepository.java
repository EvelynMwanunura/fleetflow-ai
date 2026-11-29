package com.fleetflow.backend;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TransportRequestHistoryRepository
        extends JpaRepository<TransportRequestHistory, Long> {

    List<TransportRequestHistory> findAllByTenantIdAndRequestIdOrderByChangedAtAsc(
            Long tenantId,
            Long requestId);
}
