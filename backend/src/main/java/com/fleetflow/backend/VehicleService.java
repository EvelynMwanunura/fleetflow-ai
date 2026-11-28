package com.fleetflow.backend;

import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;

@Service
public class VehicleService {

    private static final String REGISTRATION_UNIQUE_CONSTRAINT =
            "uq_vehicles_registration_number_normalized";
    private static final String UNIQUE_VIOLATION_SQL_STATE = "23505";

    private final VehicleRepository vehicleRepository;

    public VehicleService(VehicleRepository vehicleRepository) {
        this.vehicleRepository = vehicleRepository;
    }

    public List<Vehicle> getAllVehicles() {
        return vehicleRepository.findAll();
    }

   public Vehicle getVehicleById(Long id) {
    return vehicleRepository.findById(id)
            .orElseThrow(() -> new VehicleNotFoundException(id));
}

    public Vehicle createVehicle(Vehicle vehicle) {
    String registrationNumber = normalizeRegistrationNumber(
            vehicle.getRegistrationNumber());
    vehicle.setRegistrationNumber(registrationNumber);

    if (vehicleRepository.existsByRegistrationNumberIgnoreCase(
            registrationNumber)) {
        throw new DuplicateVehicleException(
                registrationNumber);
    }

    return saveVehicle(vehicle);
}
    public Vehicle updateVehicle(Long id, Vehicle updatedVehicle) {
    Vehicle existingVehicle = getVehicleById(id);
    String registrationNumber = normalizeRegistrationNumber(
            updatedVehicle.getRegistrationNumber());
    updatedVehicle.setRegistrationNumber(registrationNumber);

    vehicleRepository.findByRegistrationNumberIgnoreCase(registrationNumber)
            .filter(vehicle -> !vehicle.getId().equals(existingVehicle.getId()))
            .ifPresent(vehicle -> {
                throw new DuplicateVehicleException(
                        registrationNumber);
            });

    existingVehicle.setRegistrationNumber(
            registrationNumber);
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
        Throwable cause = exception;
        while (cause != null) {
            if (cause instanceof ConstraintViolationException violation) {
                return UNIQUE_VIOLATION_SQL_STATE.equals(
                        violation.getSQLState())
                        && REGISTRATION_UNIQUE_CONSTRAINT.equals(
                                violation.getConstraintName());
            }
            cause = cause.getCause();
        }
        return false;
    }

    private String normalizeRegistrationNumber(String registrationNumber) {
        return registrationNumber == null
                ? null
                : registrationNumber.trim().toUpperCase(Locale.ROOT);
    }

public void deleteVehicle(Long id) {
    Vehicle vehicle = getVehicleById(id);
    vehicleRepository.delete(vehicle);
}
}