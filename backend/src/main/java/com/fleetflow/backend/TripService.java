package com.fleetflow.backend;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.EnumSet;

@Service
public class TripService {

    private static final EnumSet<TripStatus> ACTIVE_STATUSES =
            EnumSet.of(TripStatus.PLANNED, TripStatus.IN_PROGRESS);
    private static final EnumSet<MaintenanceStatus> ACTIVE_MAINTENANCE =
            EnumSet.of(
                    MaintenanceStatus.SCHEDULED,
                    MaintenanceStatus.IN_PROGRESS);

    private final TripRepository tripRepository;
    private final DriverRepository driverRepository;
    private final VehicleRepository vehicleRepository;
    private final TransportRequestService requestService;
    private final DeliveryRepository deliveryRepository;
    private final MaintenanceRepository maintenanceRepository;
    private final TenantContext tenantContext;

    public TripService(
            TripRepository tripRepository,
            DriverRepository driverRepository,
            VehicleRepository vehicleRepository,
            TransportRequestService requestService,
            DeliveryRepository deliveryRepository,
            MaintenanceRepository maintenanceRepository,
            TenantContext tenantContext) {
        this.tripRepository = tripRepository;
        this.driverRepository = driverRepository;
        this.vehicleRepository = vehicleRepository;
        this.requestService = requestService;
        this.deliveryRepository = deliveryRepository;
        this.maintenanceRepository = maintenanceRepository;
        this.tenantContext = tenantContext;
    }

    @Transactional(readOnly = true)
    public Page<TripSummary> list(Pageable pageable) {
        return tripRepository.findAllByTenantId(
                        tenantContext.requireTenantId(),
                        pageable)
                .map(TripSummary::from);
    }

    @Transactional(readOnly = true)
    public TripSummary get(Long id) {
        return TripSummary.from(findScoped(id));
    }

    @Transactional
    public TripSummary dispatch(DispatchRequest request) {
        Long tenantId = tenantContext.requireTenantId();
        TransportRequest transportRequest = requestService.findScopedForUpdate(
                request.transportRequestId());
        if (transportRequest.getStatus() != TransportRequestStatus.REQUESTED) {
            throw new ResourceConflictException(
                    "Only requested transport orders can be dispatched.");
        }

        Driver driver = driverRepository.findByIdAndTenantIdForUpdate(
                        request.driverId(),
                        tenantId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Driver not found."));
        Vehicle vehicle = vehicleRepository.findByIdAndTenantIdForUpdate(
                        request.vehicleId(),
                        tenantId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Vehicle not found."));

        if (!"AVAILABLE".equals(driver.getStatus())
                || !driver.getLicenceExpiry().isAfter(
                        java.time.LocalDate.now())) {
            throw new ResourceConflictException(
                    "Driver is unavailable or has an expired licence.");
        }
        if (!"AVAILABLE".equals(vehicle.getStatus())) {
            throw new ResourceConflictException(
                    "Vehicle is not available for dispatch.");
        }
        if (tripRepository.existsByTenantIdAndDriverIdAndStatusIn(
                    tenantId,
                    driver.getId(),
                    ACTIVE_STATUSES)
                || tripRepository.existsByTenantIdAndVehicleIdAndStatusIn(
                    tenantId,
                    vehicle.getId(),
                    ACTIVE_STATUSES)) {
            throw new ResourceConflictException(
                    "Driver or vehicle already has an active assignment.");
        }
        if (maintenanceRepository.existsByTenantIdAndVehicleIdAndStatusIn(
                tenantId,
                vehicle.getId(),
                ACTIVE_MAINTENANCE)) {
            throw new ResourceConflictException(
                    "Vehicle with active maintenance cannot be dispatched.");
        }

        BigDecimal required = transportRequest.getRequiredCapacity() == null
                ? transportRequest.getCargoWeight()
                : transportRequest.getRequiredCapacity();
        if (vehicle.getCapacity() == null
                || BigDecimal.valueOf(vehicle.getCapacity())
                        .compareTo(required) < 0) {
            throw new ResourceConflictException(
                    "Vehicle capacity is insufficient for this request.");
        }

        Trip trip;
        try {
            trip = tripRepository.saveAndFlush(new Trip(
                    tenantId,
                    transportRequest.getId(),
                    transportRequest.getCustomerId(),
                    driver.getId(),
                    vehicle.getId(),
                    transportRequest.getPickupLocation(),
                    transportRequest.getDeliveryLocation(),
                    request.plannedDepartureAt()));
        } catch (DataIntegrityViolationException exception) {
            if (DatabaseConstraintViolation.isUnique(
                    exception,
                    "uq_trips_tenant_request")) {
                throw new ResourceConflictException(
                        "This transport request already has a trip.");
            }
            throw exception;
        }
        driver.setStatus("ON_TRIP");
        vehicle.setStatus("IN_USE");
        vehicleRepository.saveAndFlush(vehicle);
        requestService.markAssigned(transportRequest.getId());
        deliveryRepository.save(new Delivery(tenantId, trip.getId()));
        return TripSummary.from(trip);
    }

    @Transactional
    public TripSummary start(Long id) {
        Trip trip = findScopedForUpdate(id);
        if (trip.getStatus() != TripStatus.PLANNED) {
            throw new ResourceConflictException(
                    "Only planned trips can be started.");
        }
        trip.start(OffsetDateTime.now(ZoneOffset.UTC));
        requestService.markInProgress(trip.getTransportRequestId());
        return TripSummary.from(trip);
    }

    @Transactional
    public TripSummary complete(Long id) {
        Trip trip = findScopedForUpdate(id);
        if (trip.getStatus() != TripStatus.IN_PROGRESS) {
            throw new ResourceConflictException(
                    "Only in-progress trips can be completed.");
        }
        trip.complete(OffsetDateTime.now(ZoneOffset.UTC));
        requestService.markCompleted(trip.getTransportRequestId());
        releaseResources(trip);
        return TripSummary.from(trip);
    }

    @Transactional
    public TripSummary cancel(Long id) {
        Trip trip = findScopedForUpdate(id);
        if (trip.getStatus() != TripStatus.PLANNED) {
            throw new ResourceConflictException(
                    "Only planned trips can be cancelled.");
        }
        trip.cancel();
        requestService.markCancelled(trip.getTransportRequestId());
        deliveryRepository.findByTripIdAndTenantIdForUpdate(
                        id,
                        trip.getTenantId())
                .ifPresent(Delivery::cancelIfPending);
        releaseResources(trip);
        return TripSummary.from(trip);
    }

    private void releaseResources(Trip trip) {
        Long tenantId = trip.getTenantId();
        Driver driver = driverRepository.findByIdAndTenantIdForUpdate(
                        trip.getDriverId(),
                        tenantId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Assigned driver not found."));
        Vehicle vehicle = vehicleRepository.findByIdAndTenantIdForUpdate(
                        trip.getVehicleId(),
                        tenantId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Assigned vehicle not found."));
        driver.setStatus("AVAILABLE");
        boolean maintenance = maintenanceRepository
                .existsByTenantIdAndVehicleIdAndStatusIn(
                        tenantId,
                        vehicle.getId(),
                        ACTIVE_MAINTENANCE);
        if (!"INACTIVE".equals(vehicle.getStatus())) {
            vehicle.setStatus(maintenance ? "IN_MAINTENANCE" : "AVAILABLE");
        }
        vehicleRepository.saveAndFlush(vehicle);
    }

    private Trip findScoped(Long id) {
        return tripRepository.findByIdAndTenantId(
                        id,
                        tenantContext.requireTenantId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Trip not found."));
    }

    private Trip findScopedForUpdate(Long id) {
        return tripRepository.findByIdAndTenantIdForUpdate(
                        id,
                        tenantContext.requireTenantId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Trip not found."));
    }
}
