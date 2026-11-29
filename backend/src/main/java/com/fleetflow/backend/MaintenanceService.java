package com.fleetflow.backend;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;

@Service
public class MaintenanceService {

    private static final Set<MaintenanceStatus> ACTIVE_STATUSES =
            EnumSet.of(
                    MaintenanceStatus.SCHEDULED,
                    MaintenanceStatus.IN_PROGRESS);

    private final MaintenanceRepository maintenanceRepository;
    private final VehicleRepository vehicleRepository;
    private final TripRepository tripRepository;
    private final TenantContext tenantContext;

    public MaintenanceService(
            MaintenanceRepository maintenanceRepository,
            VehicleRepository vehicleRepository,
            TripRepository tripRepository,
            TenantContext tenantContext) {
        this.maintenanceRepository = maintenanceRepository;
        this.vehicleRepository = vehicleRepository;
        this.tripRepository = tripRepository;
        this.tenantContext = tenantContext;
    }

    @Transactional(readOnly = true)
    public Page<MaintenanceSummary> list(
            Long vehicleId,
            Pageable pageable) {
        Long tenantId = tenantContext.requireTenantId();
        if (vehicleId == null) {
            return maintenanceRepository.findAllByTenantId(tenantId, pageable)
                    .map(MaintenanceSummary::from);
        }
        requireVehicle(vehicleId, tenantId);
        return maintenanceRepository
                .findAllByTenantIdAndVehicleId(
                        tenantId,
                        vehicleId,
                        pageable)
                .map(MaintenanceSummary::from);
    }

    @Transactional
    public MaintenanceSummary create(MaintenanceRequest request) {
        Long tenantId = tenantContext.requireTenantId();
        Vehicle vehicle = vehicleRepository.findByIdAndTenantIdForUpdate(
                        request.vehicleId(),
                        tenantId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Vehicle not found."));
        if ("IN_USE".equals(vehicle.getStatus())
                || tripRepository.existsByTenantIdAndVehicleIdAndStatusIn(
                        tenantId,
                        vehicle.getId(),
                        EnumSet.of(TripStatus.PLANNED, TripStatus.IN_PROGRESS))) {
            throw new ResourceConflictException(
                    "Vehicle assigned to an active trip cannot enter maintenance.");
        }
        if (maintenanceRepository.existsByTenantIdAndVehicleIdAndStatusIn(
                tenantId,
                vehicle.getId(),
                ACTIVE_STATUSES)) {
            throw new ResourceConflictException(
                    "Vehicle already has active maintenance.");
        }
        BigDecimal vehicleMileage = vehicle.getCurrentMileage() == null
                ? BigDecimal.ZERO
                : BigDecimal.valueOf(vehicle.getCurrentMileage());
        if (request.mileage().compareTo(vehicleMileage) < 0) {
            throw new ResourceConflictException(
                    "Service mileage cannot be lower than the vehicle's current mileage.");
        }
        vehicle.setStatus("IN_MAINTENANCE");
        vehicle.setCurrentMileage(request.mileage().doubleValue());
        vehicleRepository.saveAndFlush(vehicle);
        MaintenanceRecord record = maintenanceRepository.save(
                new MaintenanceRecord(
                        tenantId,
                        vehicle.getId(),
                        request.serviceDate(),
                        request.mileage(),
                        request.description().trim(),
                        request.serviceCost(),
                        request.currency().toUpperCase(Locale.ROOT),
                        request.nextServiceDate()));
        return MaintenanceSummary.from(record);
    }

    @Transactional
    public MaintenanceSummary transition(
            Long id,
            MaintenanceStatus newStatus) {
        Long tenantId = tenantContext.requireTenantId();
        MaintenanceRecord record =
                maintenanceRepository.findByIdAndTenantIdForUpdate(
                        id,
                        tenantId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Maintenance record not found."));
        boolean valid = switch (record.getStatus()) {
            case SCHEDULED -> newStatus == MaintenanceStatus.IN_PROGRESS
                    || newStatus == MaintenanceStatus.CANCELLED;
            case IN_PROGRESS -> newStatus == MaintenanceStatus.COMPLETED
                    || newStatus == MaintenanceStatus.CANCELLED;
            case COMPLETED, CANCELLED -> false;
        };
        if (!valid) {
            throw new ResourceConflictException(
                    "Invalid maintenance status transition.");
        }
        record.setStatus(newStatus);
        if (newStatus == MaintenanceStatus.COMPLETED
                || newStatus == MaintenanceStatus.CANCELLED) {
            Vehicle vehicle = vehicleRepository.findByIdAndTenantIdForUpdate(
                            record.getVehicleId(),
                            tenantId)
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Vehicle not found."));
            boolean stillActive = maintenanceRepository
                    .findAllByTenantIdAndVehicleIdAndStatusIn(
                            tenantId,
                            vehicle.getId(),
                            ACTIVE_STATUSES)
                    .stream()
                    .anyMatch(other -> !other.getId().equals(record.getId()));
            if (!stillActive && !"INACTIVE".equals(vehicle.getStatus())) {
                vehicle.setStatus("AVAILABLE");
                vehicleRepository.saveAndFlush(vehicle);
            }
        }
        return MaintenanceSummary.from(record);
    }

    private Vehicle requireVehicle(Long id, Long tenantId) {
        return vehicleRepository.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Vehicle not found."));
    }
}
