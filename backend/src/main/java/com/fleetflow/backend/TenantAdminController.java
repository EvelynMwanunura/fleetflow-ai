package com.fleetflow.backend;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/tenants")
public class TenantAdminController {

    private final TenantRepository tenantRepository;
    private final AuthSessionRepository sessionRepository;

    public TenantAdminController(
            TenantRepository tenantRepository,
            AuthSessionRepository sessionRepository) {
        this.tenantRepository = tenantRepository;
        this.sessionRepository = sessionRepository;
    }

    @GetMapping
    public Page<TenantSummary> getTenants(Pageable pageable) {
        return tenantRepository.findAllByOrderByIdAsc(pageable)
                .map(TenantSummary::from);
    }

    @PatchMapping("/{tenantId}/deactivate")
    @Transactional
    public ResponseEntity<Void> deactivate(@PathVariable Long tenantId) {
        Tenant tenant = tenantRepository.findById(tenantId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Tenant not found."));
        tenant.deactivate();
        sessionRepository.revokeTenantSessions(tenantId);
        return ResponseEntity.noContent().build();
    }
}
