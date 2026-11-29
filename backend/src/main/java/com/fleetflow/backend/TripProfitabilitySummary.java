package com.fleetflow.backend;

import java.util.List;

public record TripProfitabilitySummary(
        Long tripId,
        List<CurrencyProfitability> byCurrency) {
}
