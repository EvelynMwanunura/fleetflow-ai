
package com.fleetflow.backend;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;



import java.util.List;

@RestController
@RequestMapping("/api/v1/vehicles")
public class VehicleController {

    private final VehicleService vehicleService;

    public VehicleController(VehicleService vehicleService) {
        this.vehicleService = vehicleService;
    }

    @GetMapping
    public List<Vehicle> getAllVehicles(
            @RequestHeader(name = "X-Tenant-ID", required = false)
            Long selectedTenantId) {
        return vehicleService.getAllVehicles(selectedTenantId);
    }

    @GetMapping("/{id}")
    public Vehicle getVehicleById(
            @PathVariable Long id,
            @RequestHeader(name = "X-Tenant-ID", required = false)
            Long selectedTenantId) {
        return vehicleService.getVehicleById(id, selectedTenantId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Vehicle createVehicle(
            @Valid @RequestBody Vehicle vehicle,
            @RequestHeader(name = "X-Tenant-ID", required = false)
            Long selectedTenantId) {
        return vehicleService.createVehicle(vehicle, selectedTenantId);
    }

    @PutMapping("/{id}")
    public Vehicle updateVehicle(
            @PathVariable Long id,
            @Valid @RequestBody Vehicle vehicle,
            @RequestHeader(name = "X-Tenant-ID", required = false)
            Long selectedTenantId) {
        return vehicleService.updateVehicle(id, vehicle, selectedTenantId);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteVehicle(
            @PathVariable Long id,
            @RequestHeader(name = "X-Tenant-ID", required = false)
            Long selectedTenantId) {
        vehicleService.deleteVehicle(id, selectedTenantId);
    }
}