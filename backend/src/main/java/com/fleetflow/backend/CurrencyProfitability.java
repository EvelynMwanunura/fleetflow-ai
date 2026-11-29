package com.fleetflow.backend;

import java.math.BigDecimal;

public record CurrencyProfitability(
        String currency,
        BigDecimal revenue,
        BigDecimal expenses,
        BigDecimal profit) {
}
