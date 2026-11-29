package com.fleetflow.backend;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record DriverRequest(
        @NotBlank @Size(max = 200) String fullName,
        @Email @Size(max = 320) String email,
        @Size(max = 50) String phone,
        @NotBlank @Size(max = 100) String licenceNumber,
        @NotNull LocalDate licenceExpiry) {
}
