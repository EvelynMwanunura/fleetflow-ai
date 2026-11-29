package com.fleetflow.backend;

import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/transport-requests")
public class TransportRequestController {

    private final TransportRequestService requestService;

    public TransportRequestController(TransportRequestService requestService) {
        this.requestService = requestService;
    }

    @GetMapping
    public Page<TransportRequestSummary> list(
            @RequestParam(required = false) TransportRequestStatus status,
            Pageable pageable) {
        return requestService.list(status, pageable);
    }

    @GetMapping("/{id}")
    public TransportRequestSummary get(@PathVariable Long id) {
        return requestService.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TransportRequestSummary create(
            @Valid @RequestBody TransportRequestRequest request) {
        return requestService.create(request);
    }

    @PutMapping("/{id}/status")
    public TransportRequestSummary updateStatus(
            @PathVariable Long id,
            @Valid @RequestBody RequestStatusUpdate update) {
        return requestService.updateStatus(id, update.status());
    }

    @GetMapping("/{id}/history")
    public List<TransportRequestHistory> history(@PathVariable Long id) {
        return requestService.history(id);
    }
}
