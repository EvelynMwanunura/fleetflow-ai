package com.fleetflow.backend;

import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/fuel")
public class FuelController {

    private final FuelService fuelService;

    public FuelController(FuelService fuelService) {
        this.fuelService = fuelService;
    }

    @GetMapping
    public Page<FuelSummary> list(
            @RequestParam(required = false) Long vehicleId,
            Pageable pageable) {
        return fuelService.list(vehicleId, pageable);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public FuelSummary create(@Valid @RequestBody FuelRequest request) {
        return fuelService.create(request);
    }

    @GetMapping("/vehicles/{vehicleId}/consumption")
    public FuelConsumptionSummary consumption(
            @PathVariable Long vehicleId) {
        return fuelService.consumption(vehicleId);
    }
}
