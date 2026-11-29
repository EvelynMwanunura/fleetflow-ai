package com.fleetflow.backend;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Locale;

@Service
public class DriverService {

    private final DriverRepository driverRepository;
    private final TenantContext tenantContext;

    public DriverService(
            DriverRepository driverRepository,
            TenantContext tenantContext) {
        this.driverRepository = driverRepository;
        this.tenantContext = tenantContext;
    }

    @Transactional(readOnly = true)
    public Page<DriverSummary> list(String status, Pageable pageable) {
        Long tenantId = tenantContext.requireTenantId();
        Page<Driver> drivers = status == null
                ? driverRepository.findAllByTenantId(tenantId, pageable)
                : driverRepository.findAllByTenantIdAndStatus(
                        tenantId,
                        status.toUpperCase(Locale.ROOT),
                        pageable);
        return drivers.map(DriverSummary::from);
    }

    @Transactional(readOnly = true)
    public DriverSummary get(Long id) {
        return DriverSummary.from(findScoped(id));
    }

    @Transactional
    public DriverSummary create(DriverRequest request) {
        Long tenantId = tenantContext.requireTenantId();
        String licenceNumber = normalizeLicence(request.licenceNumber());
        if (driverRepository.existsByTenantIdAndLicenceNumber(
                tenantId,
                licenceNumber)) {
            throw new ResourceConflictException(
                    "A driver with that licence number already exists.");
        }
        try {
            return DriverSummary.from(driverRepository.saveAndFlush(new Driver(
                    tenantId,
                    request.fullName().trim(),
                    normalizeOptional(request.email()),
                    normalizeOptional(request.phone()),
                    licenceNumber,
                    request.licenceExpiry())));
        } catch (DataIntegrityViolationException exception) {
            if (isDuplicateLicence(exception)) {
                throw duplicateLicence();
            }
            throw exception;
        }
    }

    @Transactional
    public DriverSummary update(Long id, DriverRequest request) {
        Driver driver = findScopedForUpdate(id);
        String licenceNumber = normalizeLicence(request.licenceNumber());
        Long tenantId = tenantContext.requireTenantId();
        if (!driver.getLicenceNumber().equals(licenceNumber)
                && driverRepository.existsByTenantIdAndLicenceNumber(
                        tenantId,
                        licenceNumber)) {
            throw new ResourceConflictException(
                    "A driver with that licence number already exists.");
        }
        driver.update(
                request.fullName().trim(),
                normalizeOptional(request.email()),
                normalizeOptional(request.phone()),
                licenceNumber,
                request.licenceExpiry());
        try {
            return DriverSummary.from(driverRepository.saveAndFlush(driver));
        } catch (DataIntegrityViolationException exception) {
            if (isDuplicateLicence(exception)) {
                throw duplicateLicence();
            }
            throw exception;
        }
    }

    @Transactional
    public void deactivate(Long id) {
        Driver driver = findScopedForUpdate(id);
        if ("ON_TRIP".equals(driver.getStatus())) {
            throw new ResourceConflictException(
                    "A driver assigned to an active trip cannot be deactivated.");
        }
        driver.setStatus("INACTIVE");
    }

    private Driver findScoped(Long id) {
        return driverRepository.findByIdAndTenantId(
                        id,
                        tenantContext.requireTenantId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Driver not found."));
    }

    private Driver findScopedForUpdate(Long id) {
        return driverRepository.findByIdAndTenantIdForUpdate(
                        id,
                        tenantContext.requireTenantId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Driver not found."));
    }

    private static String normalizeLicence(String value) {
        return value.trim().toUpperCase(Locale.ROOT);
    }

    private static String normalizeOptional(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static boolean isDuplicateLicence(
            DataIntegrityViolationException exception) {
        return DatabaseConstraintViolation.isUnique(
                exception,
                "uq_drivers_tenant_licence");
    }

    private static ResourceConflictException duplicateLicence() {
        return new ResourceConflictException(
                "A driver with that licence number already exists.");
    }
}
