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
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/trips")
public class TripController {

    private final TripService tripService;

    public TripController(TripService tripService) {
        this.tripService = tripService;
    }

    @GetMapping
    public Page<TripSummary> list(Pageable pageable) {
        return tripService.list(pageable);
    }

    @GetMapping("/{id}")
    public TripSummary get(@PathVariable Long id) {
        return tripService.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TripSummary dispatch(@Valid @RequestBody DispatchRequest request) {
        return tripService.dispatch(request);
    }

    @PostMapping("/{id}/start")
    public TripSummary start(@PathVariable Long id) {
        return tripService.start(id);
    }

    @PostMapping("/{id}/complete")
    public TripSummary complete(@PathVariable Long id) {
        return tripService.complete(id);
    }

    @PostMapping("/{id}/cancel")
    public TripSummary cancel(@PathVariable Long id) {
        return tripService.cancel(id);
    }
}
