package com.fleetflow.backend;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface CustomerRepository extends JpaRepository<Customer, Long> {

    Page<Customer> findAllByTenantId(Long tenantId, Pageable pageable);

    Optional<Customer> findByIdAndTenantId(Long id, Long tenantId);

    boolean existsByTenantIdAndBusinessRegistration(
            Long tenantId,
            String businessRegistration);
}
