package com.fleetflow.backend;

import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/trips/{tripId}/delivery")
public class DeliveryController {

    private final DeliveryService deliveryService;

    public DeliveryController(DeliveryService deliveryService) {
        this.deliveryService = deliveryService;
    }

    @PostMapping
    public DeliverySummary record(
            @PathVariable Long tripId,
            @Valid @RequestBody DeliveryRequest request) {
        return deliveryService.record(tripId, request);
    }

    @GetMapping
    public DeliverySummary get(@PathVariable Long tripId) {
        return deliveryService.get(tripId);
    }
}
