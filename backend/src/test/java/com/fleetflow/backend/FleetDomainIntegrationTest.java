package com.fleetflow.backend;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class FleetDomainIntegrationTest {

    @Autowired
    private TenantRepository tenantRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private ApplicationUserRepository userRepository;

    @Autowired
    private CustomerService customerService;

    @Autowired
    private DriverService driverService;

    @Autowired
    private VehicleService vehicleService;

    @Autowired
    private VehicleRepository vehicleRepository;

    @Autowired
    private TransportRequestService requestService;

    @Autowired
    private TripService tripService;

    @Autowired
    private DeliveryService deliveryService;

    @Autowired
    private DeliveryRepository deliveryRepository;

    @Autowired
    private FuelService fuelService;

    @Autowired
    private MaintenanceService maintenanceService;

    @Autowired
    private TripExpenseService expenseService;

    @Autowired
    private InvoiceService invoiceService;

    @Autowired
    private ReportService reportService;

    private Long tenantId;

    @BeforeEach
    void authenticateTenant() {
        tenantId = tenantRepository.findBySlug("legacy")
                .orElseThrow()
                .getId();
        TenantTestAuthentication.signIn(tenantId, userRepository);
    }

    @AfterEach
    void clearAuthentication() {
        TenantTestAuthentication.signOut();
    }

    @Test
    void dispatchLifecycleAndProfitabilityRemainTenantScopedAndCurrencySafe() {
        CustomerSummary customer = customerService.create(new CustomerRequest(
                "Customer " + UUID.randomUUID(),
                null,
                null,
                null,
                null,
                null,
                null));
        DriverSummary driver = driverService.create(new DriverRequest(
                "Test Driver",
                null,
                null,
                "LIC-" + UUID.randomUUID(),
                LocalDate.now().plusYears(1)));
        Vehicle vehicle = vehicleService.createVehicle(vehicle(
                "TRIP-" + UUID.randomUUID(),
                20.0,
                100.0));
        TransportRequestSummary request = requestService.create(
                new TransportRequestRequest(
                        customer.id(),
                        "Origin",
                        "Destination",
                        OffsetDateTime.now(ZoneOffset.UTC).plusDays(1),
                        "General cargo",
                        new BigDecimal("10.000"),
                        new BigDecimal("10.000")));

        TripSummary planned = tripService.dispatch(new DispatchRequest(
                request.id(),
                driver.id(),
                vehicle.getId(),
                OffsetDateTime.now(ZoneOffset.UTC).plusHours(1)));
        assertEquals(TripStatus.PLANNED, planned.status());
        assertThrows(
                ResourceConflictException.class,
                () -> tripService.dispatch(new DispatchRequest(
                        request.id(),
                        driver.id(),
                        vehicle.getId(),
                        OffsetDateTime.now(ZoneOffset.UTC).plusHours(2))));

        tripService.start(planned.id());
        TripSummary completed = tripService.complete(planned.id());
        assertEquals(TripStatus.COMPLETED, completed.status());
        assertEquals(4, requestService.history(request.id()).size());
        assertEquals(
                4,
                jdbcTemplate.queryForObject(
                        """
                                SELECT COUNT(*)
                                FROM transport_request_history history
                                JOIN app_users actor
                                  ON actor.id = history.changed_by_user_id
                                 AND actor.tenant_id = history.tenant_id
                                WHERE history.tenant_id = ? AND history.request_id = ?
                                """,
                        Integer.class,
                        tenantId,
                        request.id()));
        DeliverySummary delivery = deliveryService.record(
                planned.id(),
                new DeliveryRequest(
                        "DELIVERED",
                        "Recipient",
                        "proof-key",
                        null,
                        null));
        assertEquals("DELIVERED", delivery.status());

        expenseService.create(new TripExpenseRequest(
                planned.id(),
                "Toll",
                new BigDecimal("40.55"),
                "USD",
                OffsetDateTime.now(ZoneOffset.UTC),
                null,
                null));
        InvoiceSummary invoice = invoiceService.create(new InvoiceRequest(
                customer.id(),
                planned.id(),
                "INV-" + UUID.randomUUID(),
                new BigDecimal("150.00"),
                "USD",
                OffsetDateTime.now(ZoneOffset.UTC),
                OffsetDateTime.now(ZoneOffset.UTC).plusDays(30)));
        invoiceService.transition(invoice.id(), InvoiceStatus.ISSUED);
        invoiceService.transition(invoice.id(), InvoiceStatus.PAID);

        TripProfitabilitySummary report =
                reportService.tripProfitability(planned.id());
        assertEquals(1, report.byCurrency().size());
        assertEquals("USD", report.byCurrency().getFirst().currency());
        assertEquals(
                new BigDecimal("109.45"),
                report.byCurrency().getFirst().profit());
    }

    @Test
    void maintenanceAndFuelOperationsValidateMileageAndCalculateConsumption() {
        Vehicle vehicle = vehicleService.createVehicle(vehicle(
                "OPERATIONS-" + UUID.randomUUID(),
                10.0,
                100.0));

        FuelSummary firstFuel = fuelService.create(new FuelRequest(
                vehicle.getId(),
                OffsetDateTime.now(ZoneOffset.UTC).minusDays(2),
                new BigDecimal("20.000"),
                new BigDecimal("1.250"),
                "USD",
                new BigDecimal("100.000"),
                "Station A"));
        assertEquals(new BigDecimal("25.00"), firstFuel.totalCost());

        fuelService.create(new FuelRequest(
                vehicle.getId(),
                OffsetDateTime.now(ZoneOffset.UTC).minusDays(1),
                new BigDecimal("30.000"),
                new BigDecimal("1.500"),
                "USD",
                new BigDecimal("200.000"),
                "Station B"));
        FuelConsumptionSummary consumption =
                fuelService.consumption(vehicle.getId());
        assertEquals(new BigDecimal("30.00"), consumption.litresPer100Km());

        assertThrows(
                ResourceConflictException.class,
                () -> fuelService.create(new FuelRequest(
                        vehicle.getId(),
                        OffsetDateTime.now(ZoneOffset.UTC),
                        new BigDecimal("10.000"),
                        new BigDecimal("1.500"),
                        "USD",
                        new BigDecimal("199.000"),
                        null)));

        MaintenanceSummary maintenance = maintenanceService.create(
                new MaintenanceRequest(
                        vehicle.getId(),
                        OffsetDateTime.now(ZoneOffset.UTC),
                        new BigDecimal("200.000"),
                        "Scheduled inspection",
                        new BigDecimal("250.00"),
                        "USD",
                        OffsetDateTime.now(ZoneOffset.UTC).plusMonths(6)));
        maintenanceService.transition(
                maintenance.id(),
                MaintenanceStatus.IN_PROGRESS);
        MaintenanceSummary completed = maintenanceService.transition(
                maintenance.id(),
                MaintenanceStatus.COMPLETED);
        assertEquals(MaintenanceStatus.COMPLETED, completed.status());
    }

    @Test
    void vehicleDeletionPreservesVehiclesWithOperationalOrFinancialRecords() {
        Vehicle unusedVehicle = vehicleService.createVehicle(vehicle(
                "UNUSED-" + UUID.randomUUID(),
                10.0,
                100.0));
        vehicleService.deleteVehicle(unusedVehicle.getId());
        assertTrue(vehicleRepository.findById(unusedVehicle.getId()).isEmpty());

        TripSummary trip = createPlannedTrip("DELETE-TRIP");
        assertThrows(
                ResourceConflictException.class,
                () -> vehicleService.deleteVehicle(trip.vehicleId()));

        Vehicle maintenanceVehicle = vehicleService.createVehicle(vehicle(
                "DELETE-MAINTENANCE-" + UUID.randomUUID(),
                10.0,
                100.0));
        maintenanceService.create(new MaintenanceRequest(
                maintenanceVehicle.getId(),
                OffsetDateTime.now(ZoneOffset.UTC),
                new BigDecimal("100.00"),
                "Deletion protection",
                new BigDecimal("10.00"),
                "USD",
                null));
        assertThrows(
                ResourceConflictException.class,
                () -> vehicleService.deleteVehicle(maintenanceVehicle.getId()));

        Vehicle fuelVehicle = vehicleService.createVehicle(vehicle(
                "DELETE-FUEL-" + UUID.randomUUID(),
                10.0,
                100.0));
        fuelService.create(new FuelRequest(
                fuelVehicle.getId(),
                OffsetDateTime.now(ZoneOffset.UTC),
                new BigDecimal("5.000"),
                new BigDecimal("1.000"),
                "USD",
                new BigDecimal("100.00"),
                null));
        assertThrows(
                ResourceConflictException.class,
                () -> vehicleService.deleteVehicle(fuelVehicle.getId()));
    }

    @Test
    void vehicleDeletionDoesNotRevealVehiclesFromAnotherTenant() {
        Tenant otherTenant = tenantRepository.saveAndFlush(new Tenant(
                "Deletion Isolation " + UUID.randomUUID(),
                "delete-" + UUID.randomUUID()));
        Vehicle otherVehicle = vehicle("OTHER-TENANT-" + UUID.randomUUID(), 10, 100);
        otherVehicle.setTenantId(otherTenant.getId());
        otherVehicle = vehicleRepository.saveAndFlush(otherVehicle);

        Long otherVehicleId = otherVehicle.getId();
        assertThrows(
                VehicleNotFoundException.class,
                () -> vehicleService.deleteVehicle(otherVehicleId));
        assertTrue(vehicleRepository.existsById(otherVehicleId));
    }

    @Test
    void vehicleUpdatesPreserveActiveStateAndDoNotDecreaseMileage() {
        Vehicle activeTripVehicle = vehicleService.createVehicle(vehicle(
                "ACTIVE-STATUS-" + UUID.randomUUID(),
                10.0,
                100.0));
        TripSummary trip = createPlannedTripWithVehicle(activeTripVehicle);
        Vehicle staleStatusUpdate = vehicleUpdateRequest(
                activeTripVehicle,
                activeTripVehicle.getRegistrationNumber(),
                "INACTIVE",
                100.0);
        assertThrows(
                ResourceConflictException.class,
                () -> vehicleService.updateVehicle(
                        activeTripVehicle.getId(),
                        staleStatusUpdate));

        Vehicle maintenanceVehicle = vehicleService.createVehicle(vehicle(
                "MAINTENANCE-STATUS-" + UUID.randomUUID(),
                10.0,
                100.0));
        maintenanceService.create(new MaintenanceRequest(
                maintenanceVehicle.getId(),
                OffsetDateTime.now(ZoneOffset.UTC),
                new BigDecimal("100.00"),
                "Status protection",
                new BigDecimal("10.00"),
                "USD",
                null));
        Vehicle maintenanceUpdate = vehicleUpdateRequest(
                maintenanceVehicle,
                maintenanceVehicle.getRegistrationNumber(),
                "AVAILABLE",
                100.0);
        assertThrows(
                ResourceConflictException.class,
                () -> vehicleService.updateVehicle(
                        maintenanceVehicle.getId(),
                        maintenanceUpdate));

        Vehicle mileageVehicle = vehicleService.createVehicle(vehicle(
                "MILEAGE-" + UUID.randomUUID(),
                10.0,
                100.0));
        Vehicle mileageUpdate = vehicleUpdateRequest(
                mileageVehicle,
                mileageVehicle.getRegistrationNumber(),
                "AVAILABLE",
                99.0);
        assertThrows(
                ResourceConflictException.class,
                () -> vehicleService.updateVehicle(
                        mileageVehicle.getId(),
                        mileageUpdate));
        Vehicle validMileageUpdate = vehicleUpdateRequest(
                mileageVehicle,
                mileageVehicle.getRegistrationNumber(),
                "AVAILABLE",
                101.0);
        Vehicle mileageResult = vehicleService.updateVehicle(
                mileageVehicle.getId(),
                validMileageUpdate);
        assertEquals(101.0, mileageResult.getCurrentMileage());
    }

    @Test
    void activeTripPreventsDriverDeactivation() {
        CustomerSummary customer = customerService.create(new CustomerRequest(
                "Driver Isolation " + UUID.randomUUID(),
                null,
                null,
                null,
                null,
                null,
                null));
        DriverSummary driver = driverService.create(new DriverRequest(
                "Active Trip Driver",
                null,
                null,
                "ACTIVE-LIC-" + UUID.randomUUID(),
                LocalDate.now().plusYears(1)));
        Vehicle vehicle = vehicleService.createVehicle(vehicle(
                "ACTIVE-DISPATCH-" + UUID.randomUUID(),
                20.0,
                100.0));
        TransportRequestSummary request = requestService.create(
                new TransportRequestRequest(
                        customer.id(),
                        "Origin",
                        "Destination",
                        OffsetDateTime.now(ZoneOffset.UTC).plusDays(1),
                        "Active trip cargo",
                        new BigDecimal("10.000"),
                        new BigDecimal("10.000")));
        tripService.dispatch(new DispatchRequest(
                request.id(),
                driver.id(),
                vehicle.getId(),
                OffsetDateTime.now(ZoneOffset.UTC).plusHours(1)));

        assertThrows(
                ResourceConflictException.class,
                () -> driverService.deactivate(driver.id()));
    }

    @Test
    void tripCompletionPreservesAnInactiveVehicle() {
        Vehicle vehicle = vehicleService.createVehicle(vehicle(
                "INACTIVE-COMPLETE-" + UUID.randomUUID(),
                10.0,
                100.0));
        TripSummary trip = createPlannedTripWithVehicle(vehicle);
        vehicle.setStatus("INACTIVE");
        vehicleRepository.saveAndFlush(vehicle);

        tripService.start(trip.id());
        TripSummary completed = tripService.complete(trip.id());
        assertEquals(TripStatus.COMPLETED, completed.status());
        assertEquals(
                "INACTIVE",
                vehicleRepository.findById(vehicle.getId())
                        .orElseThrow()
                        .getStatus());
    }

    @Test
    void cancellingTripMarksPendingDeliveryCancelledAndPreservesItsRecord() {
        TripSummary planned = createPlannedTrip("CANCEL-DELIVERY");
        Long deliveryId = deliveryRepository.findByTripIdAndTenantId(
                        planned.id(),
                        tenantId)
                .orElseThrow()
                .getId();
        jdbcTemplate.update(
                "UPDATE deliveries SET notes = ?, proof_document_key = ? WHERE id = ?",
                "handover not completed",
                "proof-before-cancel",
                deliveryId);
        entityManager.clear();

        TripSummary cancelled = tripService.cancel(planned.id());

        assertEquals(TripStatus.CANCELLED, cancelled.status());
        Delivery delivery = deliveryRepository.findByTripIdAndTenantId(
                        planned.id(),
                        tenantId)
                .orElseThrow();
        assertEquals(deliveryId, delivery.getId());
        assertEquals("CANCELLED", delivery.getStatus());
        assertEquals("handover not completed", delivery.getNotes());
        assertEquals("proof-before-cancel", delivery.getProofDocumentKey());
        assertEquals(
                TransportRequestStatus.CANCELLED,
                requestService.get(planned.transportRequestId()).status());
        assertEquals("CANCELLED", deliveryService.get(planned.id()).status());
    }

    @Test
    void cancelledTripCannotBeDeliveredCompletedOrCancelledAgain() {
        TripSummary planned = createPlannedTrip("CANCEL-TRANSITIONS");
        tripService.cancel(planned.id());

        assertThrows(
                ResourceConflictException.class,
                () -> deliveryService.record(
                        planned.id(),
                        new DeliveryRequest(
                                "DELIVERED",
                                "Recipient",
                                null,
                                null,
                                null)));
        assertThrows(
                ResourceConflictException.class,
                () -> tripService.complete(planned.id()));
        assertThrows(
                ResourceConflictException.class,
                () -> tripService.start(planned.id()));
        assertThrows(
                ResourceConflictException.class,
                () -> tripService.cancel(planned.id()));
        assertThrows(
                ResourceConflictException.class,
                () -> tripService.dispatch(new DispatchRequest(
                        planned.transportRequestId(),
                        planned.driverId(),
                        planned.vehicleId(),
                        OffsetDateTime.now(ZoneOffset.UTC).plusHours(1))));
        assertEquals(
                "CANCELLED",
                deliveryRepository.findByTripIdAndTenantId(
                                planned.id(),
                                tenantId)
                        .orElseThrow()
                        .getStatus());
    }

    @Test
    void crossTenantTripAndDeliveryAccessIsNotFound() {
        Tenant otherTenant = tenantRepository.saveAndFlush(new Tenant(
                "Trip Isolation " + UUID.randomUUID(),
                "trip-" + UUID.randomUUID()));
        TenantTestAuthentication.signIn(otherTenant.getId(), userRepository);
        TripSummary otherTrip = createPlannedTrip("OTHER-TRIP");

        TenantTestAuthentication.signIn(tenantId, userRepository);
        assertThrows(
                ResourceNotFoundException.class,
                () -> tripService.get(otherTrip.id()));
        assertThrows(
                ResourceNotFoundException.class,
                () -> deliveryService.record(
                        otherTrip.id(),
                        new DeliveryRequest(
                                "DELIVERED",
                                "Recipient",
                                null,
                                null,
                                null)));
        assertThrows(
                ResourceNotFoundException.class,
                () -> requestService.history(otherTrip.transportRequestId()));
        assertThrows(
                ResourceNotFoundException.class,
                () -> deliveryService.get(otherTrip.id()));
    }

    @Test
    void directRequestStatusCannotCreateOrBreakTripAssignments() {
        CustomerSummary customer = customerService.create(new CustomerRequest(
                "Lifecycle Customer " + UUID.randomUUID(),
                null,
                null,
                null,
                null,
                null,
                null));
        TransportRequestSummary request = requestService.create(
                new TransportRequestRequest(
                        customer.id(),
                        "Origin",
                        "Destination",
                        OffsetDateTime.now(ZoneOffset.UTC).plusDays(1),
                        "Lifecycle cargo",
                        new BigDecimal("10.000"),
                        new BigDecimal("10.000")));

        assertThrows(
                ResourceConflictException.class,
                () -> requestService.updateStatus(
                        request.id(),
                        TransportRequestStatus.ASSIGNED));
        TransportRequestSummary cancelled = requestService.updateStatus(
                request.id(),
                TransportRequestStatus.CANCELLED);
        assertEquals(TransportRequestStatus.CANCELLED, cancelled.status());
        assertThrows(
                ResourceConflictException.class,
                () -> requestService.updateStatus(
                        request.id(),
                        TransportRequestStatus.CANCELLED));

        TripSummary dispatched = createPlannedTrip("DIRECT-STATUS");
        assertThrows(
                ResourceConflictException.class,
                () -> requestService.updateStatus(
                        dispatched.transportRequestId(),
                        TransportRequestStatus.CANCELLED));
        assertThrows(
                ResourceConflictException.class,
                () -> requestService.updateStatus(
                        dispatched.transportRequestId(),
                        TransportRequestStatus.COMPLETED));
    }

    @Test
    void duplicateBusinessIdentifiersReturnConflicts() {
        String licence = "DUP-LIC-" + UUID.randomUUID();
        driverService.create(new DriverRequest(
                "Duplicate Driver",
                null,
                null,
                licence,
                LocalDate.now().plusYears(1)));
        assertThrows(
                ResourceConflictException.class,
                () -> driverService.create(new DriverRequest(
                        "Duplicate Driver",
                        null,
                        null,
                        licence.toLowerCase(),
                        LocalDate.now().plusYears(1))));

        String registration = "DUP-CUSTOMER-" + UUID.randomUUID();
        customerService.create(new CustomerRequest(
                "Duplicate Customer",
                null,
                null,
                null,
                registration,
                null,
                null));
        assertThrows(
                ResourceConflictException.class,
                () -> customerService.create(new CustomerRequest(
                        "Duplicate Customer",
                        null,
                        null,
                        null,
                        registration.toLowerCase(),
                        null,
                        null)));

        TripSummary trip = createPlannedTrip("DUP-INVOICE");
        String invoiceNumber = "DUP-INV-" + UUID.randomUUID();
        InvoiceRequest invoice = new InvoiceRequest(
                requestService.get(trip.transportRequestId()).customerId(),
                trip.id(),
                invoiceNumber,
                new BigDecimal("25.00"),
                "USD",
                OffsetDateTime.now(ZoneOffset.UTC),
                null);
        invoiceService.create(invoice);
        assertThrows(
                ResourceConflictException.class,
                () -> invoiceService.create(invoice));
    }

    @Test
    void invoiceTripMustBelongToTheSelectedCustomerInServiceAndDatabase() {
        CustomerSummary tripCustomer = customerService.create(
                new CustomerRequest(
                        "Trip Customer " + UUID.randomUUID(),
                        null,
                        null,
                        null,
                        null,
                        null,
                        null));
        CustomerSummary otherCustomer = customerService.create(
                new CustomerRequest(
                        "Other Customer " + UUID.randomUUID(),
                        null,
                        null,
                        null,
                        null,
                        null,
                        null));
        DriverSummary driver = driverService.create(new DriverRequest(
                "Invoice Test Driver",
                null,
                null,
                "INV-LIC-" + UUID.randomUUID(),
                LocalDate.now().plusYears(1)));
        Vehicle vehicle = vehicleService.createVehicle(vehicle(
                "INVOICE-" + UUID.randomUUID(),
                20.0,
                100.0));
        TransportRequestSummary request = requestService.create(
                new TransportRequestRequest(
                        tripCustomer.id(),
                        "Origin",
                        "Destination",
                        OffsetDateTime.now(ZoneOffset.UTC).plusDays(1),
                        "Invoice test cargo",
                        new BigDecimal("10.000"),
                        new BigDecimal("10.000")));
        TripSummary trip = tripService.dispatch(new DispatchRequest(
                request.id(),
                driver.id(),
                vehicle.getId(),
                OffsetDateTime.now(ZoneOffset.UTC).plusHours(1)));

        InvoiceSummary validInvoice = invoiceService.create(new InvoiceRequest(
                tripCustomer.id(),
                trip.id(),
                "INV-VALID-" + UUID.randomUUID(),
                new BigDecimal("50.00"),
                "USD",
                OffsetDateTime.now(ZoneOffset.UTC),
                null));
        assertEquals(tripCustomer.id(), validInvoice.customerId());
        assertEquals(trip.id(), validInvoice.tripId());

        assertThrows(
                ResourceConflictException.class,
                () -> invoiceService.create(new InvoiceRequest(
                        otherCustomer.id(),
                        trip.id(),
                        "INV-MISMATCH-" + UUID.randomUUID(),
                        new BigDecimal("25.00"),
                        "USD",
                        OffsetDateTime.now(ZoneOffset.UTC),
                        null)));

        assertThrows(
                DataIntegrityViolationException.class,
                () -> jdbcTemplate.update(
                        """
                                INSERT INTO invoices (
                                    tenant_id, customer_id, trip_id,
                                    invoice_number, amount, currency, status,
                                    issued_at
                                ) VALUES (?, ?, ?, ?, ?, ?, 'DRAFT', CURRENT_TIMESTAMP)
                                """,
                        tenantId,
                        otherCustomer.id(),
                        trip.id(),
                        "INV-DB-MISMATCH-" + UUID.randomUUID(),
                        new BigDecimal("25.00"),
                        "USD"));
    }

    private static Vehicle vehicle(
            String registration,
            double capacity,
            double mileage) {
        Vehicle vehicle = new Vehicle();
        vehicle.setRegistrationNumber(registration);
        vehicle.setMake("FleetFlow");
        vehicle.setModel("Test Vehicle");
        vehicle.setYearOfManufacture(2024);
        vehicle.setVehicleType("VAN");
        vehicle.setCapacity(capacity);
        vehicle.setCurrentMileage(mileage);
        vehicle.setStatus("AVAILABLE");
        return vehicle;
    }

    private TripSummary createPlannedTrip(String prefix) {
        CustomerSummary customer = customerService.create(new CustomerRequest(
                prefix + " Customer " + UUID.randomUUID(),
                null,
                null,
                null,
                null,
                null,
                null));
        DriverSummary driver = driverService.create(new DriverRequest(
                prefix + " Driver",
                null,
                null,
                prefix + "-" + UUID.randomUUID(),
                LocalDate.now().plusYears(1)));
        Vehicle vehicle = vehicleService.createVehicle(vehicle(
                prefix + "-" + UUID.randomUUID(),
                20.0,
                100.0));
        TransportRequestSummary request = requestService.create(
                new TransportRequestRequest(
                        customer.id(),
                        "Origin",
                        "Destination",
                        OffsetDateTime.now(ZoneOffset.UTC).plusDays(1),
                        prefix + " cargo",
                        new BigDecimal("10.000"),
                        new BigDecimal("10.000")));
        return tripService.dispatch(new DispatchRequest(
                request.id(),
                driver.id(),
                vehicle.getId(),
                OffsetDateTime.now(ZoneOffset.UTC).plusHours(1)));
    }

    private TripSummary createPlannedTripWithVehicle(Vehicle vehicle) {
        CustomerSummary customer = customerService.create(new CustomerRequest(
                "Trip Customer " + UUID.randomUUID(),
                null,
                null,
                null,
                null,
                null,
                null));
        DriverSummary driver = driverService.create(new DriverRequest(
                "Trip Driver",
                null,
                null,
                "TRIP-LIC-" + UUID.randomUUID(),
                LocalDate.now().plusYears(1)));
        TransportRequestSummary request = requestService.create(
                new TransportRequestRequest(
                        customer.id(),
                        "Origin",
                        "Destination",
                        OffsetDateTime.now(ZoneOffset.UTC).plusDays(1),
                        "Trip cargo",
                        new BigDecimal("10.000"),
                        new BigDecimal("10.000")));
        return tripService.dispatch(new DispatchRequest(
                request.id(),
                driver.id(),
                vehicle.getId(),
                OffsetDateTime.now(ZoneOffset.UTC).plusHours(1)));
    }

    private static Vehicle vehicleUpdateRequest(
            Vehicle vehicle,
            String registration,
            String status,
            double mileage) {
        Vehicle update = new Vehicle();
        update.setVersion(vehicle.getVersion());
        update.setRegistrationNumber(registration);
        update.setMake(vehicle.getMake());
        update.setModel(vehicle.getModel());
        update.setYearOfManufacture(vehicle.getYearOfManufacture());
        update.setVehicleType(vehicle.getVehicleType());
        update.setCapacity(vehicle.getCapacity());
        update.setCurrentMileage(mileage);
        update.setStatus(status);
        return update;
    }
}
