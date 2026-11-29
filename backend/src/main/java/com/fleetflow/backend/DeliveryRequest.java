package com.fleetflow.backend;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record DeliveryRequest(
        @NotBlank String status,
        @Size(max = 200) String recipientName,
        @Size(max = 500) String proofDocumentKey,
        @Size(max = 2000) String notes,
        @Size(max = 1000) String failedReason) {
}
