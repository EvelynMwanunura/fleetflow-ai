package com.fleetflow.backend;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Locale;

@Service
public class FuelService {

    private final FuelTransactionRepository fuelRepository;
    private final VehicleRepository vehicleRepository;
    private final TenantContext tenantContext;

    public FuelService(
            FuelTransactionRepository fuelRepository,
            VehicleRepository vehicleRepository,
            TenantContext tenantContext) {
        this.fuelRepository = fuelRepository;
        this.vehicleRepository = vehicleRepository;
        this.tenantContext = tenantContext;
    }

    @Transactional(readOnly = true)
    public Page<FuelSummary> list(Long vehicleId, Pageable pageable) {
        Long tenantId = tenantContext.requireTenantId();
        Page<FuelTransaction> page;
        if (vehicleId == null) {
            page = fuelRepository.findAllByTenantId(tenantId, pageable);
        } else {
            requireVehicle(vehicleId, tenantId);
            page = fuelRepository.findAllByTenantIdAndVehicleId(
                    tenantId,
                    vehicleId,
                    pageable);
        }
        return page.map(FuelSummary::from);
    }

    @Transactional
    public FuelSummary create(FuelRequest request) {
        Long tenantId = tenantContext.requireTenantId();
        Vehicle vehicle = vehicleRepository.findByIdAndTenantIdForUpdate(
                        request.vehicleId(),
                        tenantId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Vehicle not found."));
        BigDecimal currentMileage = vehicle.getCurrentMileage() == null
                ? BigDecimal.ZERO
                : BigDecimal.valueOf(vehicle.getCurrentMileage());
        if (request.odometerReading().compareTo(currentMileage) < 0) {
            throw new ResourceConflictException(
                    "Fuel odometer reading cannot be below current vehicle mileage.");
        }
        BigDecimal totalCost = request.quantityLitres()
                .multiply(request.unitPrice())
                .setScale(2, RoundingMode.HALF_UP);
        FuelTransaction transaction = fuelRepository.save(
                new FuelTransaction(
                        tenantId,
                        vehicle.getId(),
                        request.occurredAt(),
                        request.quantityLitres(),
                        request.unitPrice(),
                        totalCost,
                        request.currency().toUpperCase(Locale.ROOT),
                        request.odometerReading(),
                        normalize(request.fuelStation())));
        vehicle.setCurrentMileage(request.odometerReading().doubleValue());
        vehicleRepository.saveAndFlush(vehicle);
        return FuelSummary.from(transaction);
    }

    @Transactional(readOnly = true)
    public FuelConsumptionSummary consumption(Long vehicleId) {
        Long tenantId = tenantContext.requireTenantId();
        requireVehicle(vehicleId, tenantId);
        List<FuelTransaction> transactions =
                fuelRepository.findAllByTenantIdAndVehicleIdOrderByOccurredAtAsc(
                        tenantId,
                        vehicleId);
        if (transactions.size() < 2) {
            throw new ResourceConflictException(
                    "At least two fuel records are required to calculate consumption.");
        }
        BigDecimal distance = transactions.get(transactions.size() - 1)
                .getOdometerReading()
                .subtract(transactions.get(0).getOdometerReading());
        if (distance.signum() <= 0) {
            throw new ResourceConflictException(
                    "Fuel records do not contain a positive odometer distance.");
        }
        BigDecimal fuelUsedAfterInitialFill = transactions.stream()
                .skip(1)
                .map(FuelTransaction::getQuantityLitres)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal consumption = fuelUsedAfterInitialFill
                .multiply(BigDecimal.valueOf(100))
                .divide(distance, 2, RoundingMode.HALF_UP);
        return new FuelConsumptionSummary(
                vehicleId,
                transactions.size(),
                distance,
                consumption);
    }

    private Vehicle requireVehicle(Long id, Long tenantId) {
        return vehicleRepository.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Vehicle not found."));
    }

    private static String normalize(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
