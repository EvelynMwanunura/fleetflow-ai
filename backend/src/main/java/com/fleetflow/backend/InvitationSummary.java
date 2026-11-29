package com.fleetflow.backend;

import java.time.OffsetDateTime;

public record InvitationSummary(String email, OffsetDateTime expiresAt) {
}
