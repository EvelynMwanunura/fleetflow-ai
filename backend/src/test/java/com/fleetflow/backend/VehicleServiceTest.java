package com.fleetflow.backend;

import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;

import java.lang.reflect.Field;
import java.sql.SQLException;
import java.time.Year;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class VehicleServiceTest {

    private VehicleRepository vehicleRepository;
    private TripRepository tripRepository;
    private MaintenanceRepository maintenanceRepository;
    private FuelTransactionRepository fuelRepository;
    private VehicleService vehicleService;
    private TenantContext tenantContext;
    private ValidatorFactory validatorFactory;
    private Validator validator;

    @BeforeEach
    void setUp() {
        vehicleRepository = mock(VehicleRepository.class);
        tripRepository = mock(TripRepository.class);
        maintenanceRepository = mock(MaintenanceRepository.class);
        fuelRepository = mock(FuelTransactionRepository.class);
        tenantContext = mock(TenantContext.class);
        when(tenantContext.requireTenantId()).thenReturn(1L);
        vehicleService = new VehicleService(
                vehicleRepository,
                tripRepository,
                maintenanceRepository,
                fuelRepository,
                tenantContext);
        validatorFactory = Validation.buildDefaultValidatorFactory();
        validator = validatorFactory.getValidator();
    }

    @AfterEach
    void tearDown() {
        validatorFactory.close();
    }

    @Test
    void createVehicleSavesAndReturnsVehicleWhenRegistrationIsAvailable() {
        Vehicle vehicle = createVehicle("REG-001");
        when(vehicleRepository.existsByTenantIdAndRegistrationNumberIgnoreCase(
                1L, "REG-001"))
                .thenReturn(false);
        when(vehicleRepository.saveAndFlush(vehicle)).thenReturn(vehicle);

        Vehicle result = vehicleService.createVehicle(vehicle);

        assertSame(vehicle, result);
        assertNull(vehicle.getVersion());
        verify(vehicleRepository).saveAndFlush(vehicle);
    }

    @Test
    void createVehicleThrowsDuplicateVehicleExceptionWhenRegistrationExists() {
        Vehicle vehicle = createVehicle("REG-001");
        when(vehicleRepository.existsByTenantIdAndRegistrationNumberIgnoreCase(
                1L, "REG-001"))
                .thenReturn(true);

        assertThrows(
                DuplicateVehicleException.class,
                () -> vehicleService.createVehicle(vehicle));

        verify(vehicleRepository, never()).saveAndFlush(any(Vehicle.class));
    }

    @Test
    void createVehicleTrimsAndUppercasesRegistrationBeforeCheckingAndSaving() {
        Vehicle vehicle = createVehicle("\treg-001\r\n");
        when(vehicleRepository.existsByTenantIdAndRegistrationNumberIgnoreCase(
                1L, "REG-001"))
                .thenReturn(false);
        when(vehicleRepository.saveAndFlush(vehicle)).thenReturn(vehicle);

        Vehicle result = vehicleService.createVehicle(vehicle);

        assertSame(vehicle, result);
        assertEquals("REG-001", vehicle.getRegistrationNumber());
        verify(vehicleRepository)
                .existsByTenantIdAndRegistrationNumberIgnoreCase(
                        1L, "REG-001");
        verify(vehicleRepository).saveAndFlush(vehicle);
    }

    @Test
    void createVehicleNormalizesTabsAndInteriorAsciiWhitespace() {
        Vehicle vehicle = createVehicle("reg\t-001\r\n");
        when(vehicleRepository.existsByTenantIdAndRegistrationNumberIgnoreCase(
                1L, "REG -001"))
                .thenReturn(false);
        when(vehicleRepository.saveAndFlush(vehicle)).thenReturn(vehicle);

        vehicleService.createVehicle(vehicle);

        assertEquals("REG -001", vehicle.getRegistrationNumber());
        verify(vehicleRepository)
                .existsByTenantIdAndRegistrationNumberIgnoreCase(
                        1L, "REG -001");
    }

    @Test
    void createVehicleTranslatesNormalizedRegistrationUniqueViolation() {
        Vehicle vehicle = createVehicle("REG-001");
        when(vehicleRepository.existsByTenantIdAndRegistrationNumberIgnoreCase(
                1L, "REG-001"))
                .thenReturn(false);
        when(vehicleRepository.saveAndFlush(vehicle))
                .thenThrow(databaseIntegrityViolation(
                        "23505",
                        "uq_vehicles_tenant_registration_number_normalized"));

        DuplicateVehicleException exception = assertThrows(
                DuplicateVehicleException.class,
                () -> vehicleService.createVehicle(vehicle));

        assertEquals(
                "A vehicle with registration number REG-001 already exists.",
                exception.getMessage());
    }

    @Test
    void createVehicleRethrowsUnrelatedDatabaseDataViolationUnchanged() {
        Vehicle vehicle = createVehicle("REG-001");
        when(vehicleRepository.existsByTenantIdAndRegistrationNumberIgnoreCase(
                1L, "REG-001"))
                .thenReturn(false);
        DataIntegrityViolationException integrityViolation =
                databaseIntegrityViolation("23514", "ck_vehicles_status");
        when(vehicleRepository.saveAndFlush(vehicle))
                .thenThrow(integrityViolation);

        DataIntegrityViolationException exception = assertThrows(
                DataIntegrityViolationException.class,
                () -> vehicleService.createVehicle(vehicle));

        assertSame(integrityViolation, exception);
    }

    @Test
    void getAllVehiclesReturnsVehiclesFromRepository() {
        List<Vehicle> vehicles = List.of(
                createVehicle("REG-001"),
                createVehicle("REG-002"));
        when(vehicleRepository.findAllByTenantId(1L)).thenReturn(vehicles);

        List<Vehicle> result = vehicleService.getAllVehicles();

        assertSame(vehicles, result);
    }

    @Test
    void getVehicleByIdReturnsVehicleWhenItExists() {
        Vehicle vehicle = createVehicle("REG-001");
        when(vehicleRepository.findByIdAndTenantId(1L, 1L))
                .thenReturn(Optional.of(vehicle));

        Vehicle result = vehicleService.getVehicleById(1L);

        assertSame(vehicle, result);
    }

    @Test
    void getVehicleByIdThrowsVehicleNotFoundExceptionWhenItDoesNotExist() {
        when(vehicleRepository.findByIdAndTenantId(1L, 1L))
                .thenReturn(Optional.empty());

        assertThrows(
                VehicleNotFoundException.class,
                () -> vehicleService.getVehicleById(1L));
    }

    @Test
    void updateVehicleCopiesFieldsAndSavesExistingVehicle() throws Exception {
        Vehicle existingVehicle = createVehicle(1L, "REG-001");
        Vehicle updatedVehicle = createVehicle("REG-002");
        updatedVehicle.setMake("Updated Make");
        updatedVehicle.setModel("Updated Model");
        updatedVehicle.setYearOfManufacture(2025);
        updatedVehicle.setVehicleType("TRUCK");
        updatedVehicle.setCapacity(12.5);
        updatedVehicle.setCurrentMileage(1000.0);
        updatedVehicle.setStatus("IN_USE");

        when(vehicleRepository.findByIdAndTenantId(1L, 1L))
                .thenReturn(Optional.of(existingVehicle));
        when(vehicleRepository.findByTenantIdAndRegistrationNumberIgnoreCase(
                1L, "REG-002"))
                .thenReturn(Optional.empty());
        when(vehicleRepository.saveAndFlush(existingVehicle))
                .thenReturn(existingVehicle);

        Vehicle result = vehicleService.updateVehicle(1L, updatedVehicle);

        assertSame(existingVehicle, result);
        assertEquals("REG-002", existingVehicle.getRegistrationNumber());
        assertEquals("Updated Make", existingVehicle.getMake());
        assertEquals("Updated Model", existingVehicle.getModel());
        assertEquals(2025, existingVehicle.getYearOfManufacture());
        assertEquals("TRUCK", existingVehicle.getVehicleType());
        assertEquals(12.5, existingVehicle.getCapacity());
        assertEquals(1000.0, existingVehicle.getCurrentMileage());
        assertEquals("IN_USE", existingVehicle.getStatus());
        verify(vehicleRepository).saveAndFlush(existingVehicle);
    }

    @Test
    void updateVehicleRejectsMissingVersion() {
        Vehicle updatedVehicle = createVehicle("REG-002");
        updatedVehicle.setVersion(null);

        assertThrows(
                VehicleVersionRequiredException.class,
                () -> vehicleService.updateVehicle(1L, updatedVehicle));

        verify(vehicleRepository, never()).findByIdAndTenantId(1L, 1L);
        verify(vehicleRepository, never()).saveAndFlush(any(Vehicle.class));
    }

    @Test
    void updateVehicleRejectsStaleVersion() throws Exception {
        Vehicle existingVehicle = createVehicle(1L, "REG-001");
        Vehicle updatedVehicle = createVehicle("REG-002");
        updatedVehicle.setVersion(1L);
        when(vehicleRepository.findByIdAndTenantId(1L, 1L))
                .thenReturn(Optional.of(existingVehicle));

        assertThrows(
                StaleVehicleException.class,
                () -> vehicleService.updateVehicle(1L, updatedVehicle));

        verify(vehicleRepository, never()).saveAndFlush(any(Vehicle.class));
    }

    @Test
    void updateVehicleTranslatesOptimisticLockFailure() throws Exception {
        Vehicle existingVehicle = createVehicle(1L, "REG-001");
        Vehicle updatedVehicle = createVehicle("REG-002");
        when(vehicleRepository.findByIdAndTenantId(1L, 1L))
                .thenReturn(Optional.of(existingVehicle));
        when(vehicleRepository.findByTenantIdAndRegistrationNumberIgnoreCase(
                1L, "REG-002"))
                .thenReturn(Optional.empty());
        when(vehicleRepository.saveAndFlush(existingVehicle))
                .thenThrow(new OptimisticLockingFailureException(
                        "Vehicle was concurrently updated"));

        assertThrows(
                StaleVehicleException.class,
                () -> vehicleService.updateVehicle(1L, updatedVehicle));
    }

    @Test
    void updateVehicleTranslatesOptimisticLockFailureDuringLockedLookup() {
        Vehicle updatedVehicle = createVehicle("REG-002");
        when(vehicleRepository.findByIdAndTenantIdForUpdate(1L, 1L))
                .thenThrow(new OptimisticLockingFailureException(
                        "Vehicle was concurrently updated"));

        assertThrows(
                StaleVehicleException.class,
                () -> vehicleService.updateVehicle(1L, updatedVehicle));

        verify(vehicleRepository, never()).saveAndFlush(any(Vehicle.class));
    }

    @Test
    void updateVehicleRethrowsUnrelatedPersistenceFailure() throws Exception {
        Vehicle existingVehicle = createVehicle(1L, "REG-001");
        Vehicle updatedVehicle = createVehicle("REG-002");
        DataIntegrityViolationException integrityViolation =
                databaseIntegrityViolation("23514", "ck_vehicles_status");
        when(vehicleRepository.findByIdAndTenantId(1L, 1L))
                .thenReturn(Optional.of(existingVehicle));
        when(vehicleRepository.findByTenantIdAndRegistrationNumberIgnoreCase(
                1L, "REG-002"))
                .thenReturn(Optional.empty());
        when(vehicleRepository.saveAndFlush(existingVehicle))
                .thenThrow(integrityViolation);

        DataIntegrityViolationException exception = assertThrows(
                DataIntegrityViolationException.class,
                () -> vehicleService.updateVehicle(1L, updatedVehicle));

        assertSame(integrityViolation, exception);
    }

    @Test
    void updateVehicleAllowsVehicleToKeepItsOwnRegistrationNumber() throws Exception {
        Vehicle existingVehicle = createVehicle(1L, "REG-001");
        Vehicle updatedVehicle = createVehicle("\treg-001\r\n");
        when(vehicleRepository.findByIdAndTenantId(1L, 1L))
                .thenReturn(Optional.of(existingVehicle));
        when(vehicleRepository.findByTenantIdAndRegistrationNumberIgnoreCase(
                1L, "REG-001"))
                .thenReturn(Optional.of(existingVehicle));
        when(vehicleRepository.saveAndFlush(existingVehicle))
                .thenReturn(existingVehicle);

        Vehicle result = vehicleService.updateVehicle(1L, updatedVehicle);

        assertSame(existingVehicle, result);
        assertEquals("REG-001", existingVehicle.getRegistrationNumber());
        verify(vehicleRepository).saveAndFlush(existingVehicle);
    }

    @Test
    void updateVehicleRejectsCaseInsensitiveDuplicateRegistration()
            throws Exception {
        Vehicle existingVehicle = createVehicle(1L, "REG-001");
        Vehicle otherVehicle = createVehicle(2L, "reg-002");
        Vehicle updatedVehicle = createVehicle(" reg-002 ");
        when(vehicleRepository.findByIdAndTenantId(1L, 1L))
                .thenReturn(Optional.of(existingVehicle));
        when(vehicleRepository.findByTenantIdAndRegistrationNumberIgnoreCase(
                1L, "REG-002"))
                .thenReturn(Optional.of(otherVehicle));

        assertThrows(
                DuplicateVehicleException.class,
                () -> vehicleService.updateVehicle(1L, updatedVehicle));

        verify(vehicleRepository, never()).saveAndFlush(any(Vehicle.class));
    }

    @Test
    void vehicleValidationAcceptsApprovedTypesAndStatuses() {
        List<String> approvedTypes = List.of(
                "TRUCK", "PICKUP", "VAN", "BUS", "TRAILER", "CAR", "OTHER");
        List<String> approvedStatuses = List.of(
                "AVAILABLE", "IN_USE", "IN_MAINTENANCE", "INACTIVE");

        for (String type : approvedTypes) {
            Vehicle vehicle = createVehicle("REG-001");
            vehicle.setVehicleType(type);
            assertFalse(invalidFields(vehicle).contains("vehicleType"), type);
        }

        for (String status : approvedStatuses) {
            Vehicle vehicle = createVehicle("REG-001");
            vehicle.setStatus(status);
            assertFalse(invalidFields(vehicle).contains("status"), status);
        }
    }

    @Test
    void vehicleValidationRejectsUnapprovedTypesAndStatuses() {
        Vehicle vehicle = createVehicle("REG-001");
        vehicle.setVehicleType("Truck");
        vehicle.setStatus("IN_SERVICE");

        Set<String> invalidFields = invalidFields(vehicle);

        assertTrue(invalidFields.contains("vehicleType"));
        assertTrue(invalidFields.contains("status"));
    }

    @Test
    void vehicleValidationEnforcesYearBoundaries() {
        int currentYear = Year.now().getValue();

        Vehicle vehicle = createVehicle("REG-001");
        vehicle.setYearOfManufacture(1899);
        assertTrue(invalidFields(vehicle).contains("yearOfManufacture"));

        vehicle.setYearOfManufacture(1900);
        assertFalse(invalidFields(vehicle).contains("yearOfManufacture"));

        vehicle.setYearOfManufacture(currentYear + 1);
        assertFalse(invalidFields(vehicle).contains("yearOfManufacture"));

        vehicle.setYearOfManufacture(currentYear + 2);
        assertTrue(invalidFields(vehicle).contains("yearOfManufacture"));
    }

    @Test
    void vehicleValidationRejectsNegativeCapacityAndMileage() {
        Vehicle vehicle = createVehicle("REG-001");
        vehicle.setCapacity(-0.1);
        vehicle.setCurrentMileage(-0.1);

        Set<String> invalidFields = invalidFields(vehicle);

        assertTrue(invalidFields.contains("capacity"));
        assertTrue(invalidFields.contains("currentMileage"));
    }

    @Test
    void vehicleValidationAllowsNullCapacityAndMileage() {
        Vehicle vehicle = createVehicle("REG-001");
        vehicle.setCapacity(null);
        vehicle.setCurrentMileage(null);

        Set<String> invalidFields = invalidFields(vehicle);

        assertFalse(invalidFields.contains("capacity"));
        assertFalse(invalidFields.contains("currentMileage"));
    }

    @Test
    void vehicleValidationRejectsBlankRegistrationMakeAndModel() {
        Vehicle vehicle = createVehicle("REG-001");
        vehicle.setRegistrationNumber("  ");
        vehicle.setMake(" ");
        vehicle.setModel("");

        Set<String> invalidFields = invalidFields(vehicle);

        assertTrue(invalidFields.contains("registrationNumber"));
        assertTrue(invalidFields.contains("make"));
        assertTrue(invalidFields.contains("model"));
    }

    @Test
    void deleteVehicleDeletesVehicleWhenItExists() throws Exception {
        Vehicle vehicle = createVehicle(1L, "REG-001");
        when(vehicleRepository.findByIdAndTenantIdForUpdate(1L, 1L))
                .thenReturn(Optional.of(vehicle));

        vehicleService.deleteVehicle(1L);

        verify(vehicleRepository).delete(vehicle);
        verify(vehicleRepository).flush();
    }

    @Test
    void deleteVehicleThrowsVehicleNotFoundExceptionWhenItDoesNotExist() {
        when(vehicleRepository.findByIdAndTenantIdForUpdate(1L, 1L))
                .thenReturn(Optional.empty());

        assertThrows(
                VehicleNotFoundException.class,
                () -> vehicleService.deleteVehicle(1L));

        verify(vehicleRepository, never()).delete(any(Vehicle.class));
    }

    @Test
    void deleteVehicleRejectsVehicleReferencedByTrip() throws Exception {
        Vehicle vehicle = createVehicle(1L, "REG-001");
        when(vehicleRepository.findByIdAndTenantIdForUpdate(1L, 1L))
                .thenReturn(Optional.of(vehicle));
        when(tripRepository.existsByTenantIdAndVehicleId(1L, 1L))
                .thenReturn(true);

        assertThrows(
                ResourceConflictException.class,
                () -> vehicleService.deleteVehicle(1L));

        verify(vehicleRepository, never()).delete(any(Vehicle.class));
    }

    @Test
    void deleteVehicleRejectsVehicleReferencedByMaintenance() throws Exception {
        Vehicle vehicle = createVehicle(1L, "REG-001");
        when(vehicleRepository.findByIdAndTenantIdForUpdate(1L, 1L))
                .thenReturn(Optional.of(vehicle));
        when(maintenanceRepository.existsByTenantIdAndVehicleId(1L, 1L))
                .thenReturn(true);

        assertThrows(
                ResourceConflictException.class,
                () -> vehicleService.deleteVehicle(1L));

        verify(vehicleRepository, never()).delete(any(Vehicle.class));
    }

    @Test
    void deleteVehicleRejectsVehicleReferencedByFuelRecord() throws Exception {
        Vehicle vehicle = createVehicle(1L, "REG-001");
        when(vehicleRepository.findByIdAndTenantIdForUpdate(1L, 1L))
                .thenReturn(Optional.of(vehicle));
        when(fuelRepository.existsByTenantIdAndVehicleId(1L, 1L))
                .thenReturn(true);

        assertThrows(
                ResourceConflictException.class,
                () -> vehicleService.deleteVehicle(1L));

        verify(vehicleRepository, never()).delete(any(Vehicle.class));
    }

    @Test
    void deleteVehicleDoesNotTranslateUnrelatedForeignKeyViolation()
            throws Exception {
        Vehicle vehicle = createVehicle(1L, "REG-001");
        DataIntegrityViolationException integrityViolation =
                databaseIntegrityViolation("23503", "fk_unrelated_record");
        when(vehicleRepository.findByIdAndTenantIdForUpdate(1L, 1L))
                .thenReturn(Optional.of(vehicle));
        org.mockito.Mockito.doThrow(integrityViolation)
                .when(vehicleRepository).flush();

        DataIntegrityViolationException exception = assertThrows(
                DataIntegrityViolationException.class,
                () -> vehicleService.deleteVehicle(1L));

        assertSame(integrityViolation, exception);
    }

    private static Vehicle createVehicle(String registrationNumber) {
        Vehicle vehicle = new Vehicle();
        vehicle.setVersion(0L);
        vehicle.setRegistrationNumber(registrationNumber);
        vehicle.setMake("FleetFlow");
        vehicle.setModel("Transit");
        vehicle.setYearOfManufacture(2024);
        vehicle.setVehicleType("VAN");
        vehicle.setCapacity(5.0);
        vehicle.setCurrentMileage(100.0);
        vehicle.setStatus("AVAILABLE");
        return vehicle;
    }

    private static DataIntegrityViolationException databaseIntegrityViolation(
            String sqlState,
            String constraintName) {
        ConstraintViolationException cause = new ConstraintViolationException(
                "Database integrity violation",
                new SQLException("Database integrity violation", sqlState),
                constraintName);
        return new DataIntegrityViolationException(
                "Database integrity violation", cause);
    }

    private Set<String> invalidFields(Vehicle vehicle) {
        return validator.validate(vehicle).stream()
                .map(violation -> violation.getPropertyPath().toString())
                .collect(Collectors.toSet());
    }

    private static Vehicle createVehicle(Long id, String registrationNumber)
            throws Exception {
        Vehicle vehicle = createVehicle(registrationNumber);
        Field idField = Vehicle.class.getDeclaredField("id");
        idField.setAccessible(true);
        idField.set(vehicle, id);
        return vehicle;
    }
}
