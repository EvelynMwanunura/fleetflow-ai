package com.fleetflow.backend;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/reports")
public class ReportController {

    private final ReportService reportService;

    public ReportController(ReportService reportService) {
        this.reportService = reportService;
    }

    @GetMapping("/trips/{tripId}/profitability")
    public TripProfitabilitySummary tripProfitability(
            @PathVariable Long tripId) {
        return reportService.tripProfitability(tripId);
    }
}
