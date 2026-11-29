package com.fleetflow.backend;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;
import java.util.EnumSet;
import java.util.Optional;

@Service
public class VehicleService {

    private static final String REGISTRATION_UNIQUE_CONSTRAINT =
            "uq_vehicles_tenant_registration_number_normalized";

    private final VehicleRepository vehicleRepository;
    private final TripRepository tripRepository;
    private final MaintenanceRepository maintenanceRepository;
    private final FuelTransactionRepository fuelRepository;
    private final TenantContext tenantContext;

    public VehicleService(
            VehicleRepository vehicleRepository,
            TripRepository tripRepository,
            MaintenanceRepository maintenanceRepository,
            FuelTransactionRepository fuelRepository,
            TenantContext tenantContext) {
        this.vehicleRepository = vehicleRepository;
        this.tripRepository = tripRepository;
        this.maintenanceRepository = maintenanceRepository;
        this.fuelRepository = fuelRepository;
        this.tenantContext = tenantContext;
    }

    public List<Vehicle> getAllVehicles() {
        return getAllVehiclesForTenant(tenantContext.requireTenantId());
    }

    public List<Vehicle> getAllVehicles(Long selectedTenantId) {
        return getAllVehiclesForTenant(
                tenantContext.requireVehicleTenantId(selectedTenantId));
    }

    private List<Vehicle> getAllVehiclesForTenant(Long tenantId) {
        return vehicleRepository.findAllByTenantId(tenantId);
    }

    public Vehicle getVehicleById(Long id) {
        return getVehicleByIdForTenant(id, tenantContext.requireTenantId());
    }

    public Vehicle getVehicleById(Long id, Long selectedTenantId) {
        return getVehicleByIdForTenant(
                id,
                tenantContext.requireVehicleTenantId(selectedTenantId));
    }

    private Vehicle getVehicleByIdForTenant(Long id, Long tenantId) {
        return vehicleRepository.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new VehicleNotFoundException(id));
    }

    public Vehicle createVehicle(Vehicle vehicle) {
        return createVehicleForTenant(
                vehicle,
                tenantContext.requireTenantId());
    }

    public Vehicle createVehicle(Vehicle vehicle, Long selectedTenantId) {
        return createVehicleForTenant(
                vehicle,
                tenantContext.requireVehicleTenantId(selectedTenantId));
    }

    private Vehicle createVehicleForTenant(Vehicle vehicle, Long tenantId) {
        vehicle.setVersion(null);
        vehicle.setTenantId(tenantId);
        String registrationNumber = normalizeRegistrationNumber(
                vehicle.getRegistrationNumber());
        vehicle.setRegistrationNumber(registrationNumber);

        if (vehicleRepository.existsByTenantIdAndRegistrationNumberIgnoreCase(
                tenantId,
                registrationNumber)) {
            throw new DuplicateVehicleException(registrationNumber);
        }

        return saveVehicle(vehicle);
    }

    @Transactional
    public Vehicle updateVehicle(Long id, Vehicle updatedVehicle) {
        return updateVehicleForTenant(
                id,
                updatedVehicle,
                tenantContext.requireTenantId());
    }

    @Transactional
    public Vehicle updateVehicle(
            Long id,
            Vehicle updatedVehicle,
            Long selectedTenantId) {
        return updateVehicleForTenant(
                id,
                updatedVehicle,
                tenantContext.requireVehicleTenantId(selectedTenantId));
    }

    private Vehicle updateVehicleForTenant(
            Long id,
            Vehicle updatedVehicle,
            Long tenantId) {
        Long expectedVersion = updatedVehicle.getVersion();
        if (expectedVersion == null) {
            throw new VehicleVersionRequiredException();
        }

        Optional<Vehicle> lockedVehicle;
        try {
            lockedVehicle = vehicleRepository
                    .findByIdAndTenantIdForUpdate(id, tenantId);
        } catch (OptimisticLockingFailureException exception) {
            throw new StaleVehicleException(id);
        }
        Vehicle existingVehicle = lockedVehicle.orElseGet(
                () -> getVehicleByIdForTenant(id, tenantId));
        if (!Objects.equals(expectedVersion, existingVehicle.getVersion())) {
            throw new StaleVehicleException(id);
        }

        boolean activeTrip = tripRepository
                .existsByTenantIdAndVehicleIdAndStatusIn(
                        tenantId,
                        id,
                        EnumSet.of(
                                TripStatus.PLANNED,
                                TripStatus.IN_PROGRESS));
        boolean activeMaintenance = maintenanceRepository
                .existsByTenantIdAndVehicleIdAndStatusIn(
                        tenantId,
                        id,
                        EnumSet.of(
                                MaintenanceStatus.SCHEDULED,
                                MaintenanceStatus.IN_PROGRESS));
        if ((activeTrip || activeMaintenance)
                && ("AVAILABLE".equals(updatedVehicle.getStatus())
                        || "INACTIVE".equals(updatedVehicle.getStatus()))) {
            throw new ResourceConflictException(
                    "A vehicle with an active trip or maintenance record "
                            + "cannot be made AVAILABLE or INACTIVE.");
        }
        if (existingVehicle.getCurrentMileage() != null
                && updatedVehicle.getCurrentMileage() != null
                && updatedVehicle.getCurrentMileage()
                        < existingVehicle.getCurrentMileage()) {
            throw new ResourceConflictException(
                    "Vehicle mileage cannot decrease through an ordinary update.");
        }

        String registrationNumber = normalizeRegistrationNumber(
                updatedVehicle.getRegistrationNumber());
        updatedVehicle.setRegistrationNumber(registrationNumber);

        vehicleRepository.findByTenantIdAndRegistrationNumberIgnoreCase(
                        tenantId,
                        registrationNumber)
                .filter(vehicle -> !vehicle.getId().equals(existingVehicle.getId()))
                .ifPresent(vehicle -> {
                    throw new DuplicateVehicleException(registrationNumber);
                });

        existingVehicle.setRegistrationNumber(registrationNumber);
        existingVehicle.setMake(updatedVehicle.getMake());
        existingVehicle.setModel(updatedVehicle.getModel());
        existingVehicle.setYearOfManufacture(
                updatedVehicle.getYearOfManufacture());
        existingVehicle.setVehicleType(updatedVehicle.getVehicleType());
        existingVehicle.setCapacity(updatedVehicle.getCapacity());
        existingVehicle.setCurrentMileage(updatedVehicle.getCurrentMileage());
        existingVehicle.setStatus(updatedVehicle.getStatus());

        return saveVehicle(existingVehicle);
    }

    private Vehicle saveVehicle(Vehicle vehicle) {
        try {
            return vehicleRepository.saveAndFlush(vehicle);
        } catch (OptimisticLockingFailureException exception) {
            throw new StaleVehicleException(vehicle.getId());
        } catch (DataIntegrityViolationException exception) {
            if (isRegistrationUniqueViolation(exception)) {
                throw new DuplicateVehicleException(
                        vehicle.getRegistrationNumber());
            }
            throw exception;
        }
    }

    private boolean isRegistrationUniqueViolation(
            DataIntegrityViolationException exception) {
        return DatabaseConstraintViolation.isUnique(
                exception,
                REGISTRATION_UNIQUE_CONSTRAINT);
    }

    private String normalizeRegistrationNumber(String registrationNumber) {
        return registrationNumber == null
                ? null
                : registrationNumber
                        .replaceAll("[\\t\\n\\x0B\\f\\r]", " ")
                        .trim()
                        .toUpperCase(java.util.Locale.ROOT);
    }

    @Transactional
    public void deleteVehicle(Long id) {
        deleteVehicleForTenant(id, tenantContext.requireTenantId());
    }

    @Transactional
    public void deleteVehicle(Long id, Long selectedTenantId) {
        deleteVehicleForTenant(
                id,
                tenantContext.requireVehicleTenantId(selectedTenantId));
    }

    private void deleteVehicleForTenant(Long id, Long tenantId) {
        Vehicle vehicle = vehicleRepository.findByIdAndTenantIdForUpdate(id, tenantId)
                .orElseThrow(() -> new VehicleNotFoundException(id));
        if (tripRepository.existsByTenantIdAndVehicleId(tenantId, id)
                || maintenanceRepository.existsByTenantIdAndVehicleId(
                        tenantId,
                        id)
                || fuelRepository.existsByTenantIdAndVehicleId(tenantId, id)) {
            throw vehicleHasDependencies();
        }
        try {
            vehicleRepository.delete(vehicle);
            vehicleRepository.flush();
        } catch (DataIntegrityViolationException exception) {
            if (DatabaseConstraintViolation.isForeignKey(
                    exception,
                    "fk_trips_vehicle",
                    "fk_maintenance_vehicle",
                    "fk_fuel_vehicle")) {
                throw vehicleHasDependencies();
            }
            throw exception;
        }
    }

    private static ResourceConflictException vehicleHasDependencies() {
        return new ResourceConflictException(
                "Vehicle has operational or financial records and cannot be deleted. "
                        + "Set its status to INACTIVE instead.");
    }
}