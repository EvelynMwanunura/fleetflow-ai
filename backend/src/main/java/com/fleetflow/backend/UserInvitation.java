package com.fleetflow.backend;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.OffsetDateTime;

@Entity
@Table(name = "user_invitations")
public class UserInvitation {

    @Id
    @Column(name = "token_hash", length = 64)
    private String tokenHash;

    @Column(name = "tenant_id", nullable = false)
    private Long tenantId;

    @Column(nullable = false, length = 320)
    private String email;

    @Column(name = "display_name", nullable = false, length = 200)
    private String displayName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private UserRole role;

    @Column(name = "expires_at", nullable = false)
    private OffsetDateTime expiresAt;

    @Column(name = "accepted_at")
    private OffsetDateTime acceptedAt;

    @Column(name = "created_by_user_id", nullable = false)
    private Long createdByUserId;

    protected UserInvitation() {
    }

    public UserInvitation(
            String tokenHash,
            Long tenantId,
            String email,
            String displayName,
            UserRole role,
            OffsetDateTime expiresAt,
            Long createdByUserId) {
        this.tokenHash = tokenHash;
        this.tenantId = tenantId;
        this.email = email;
        this.displayName = displayName;
        this.role = role;
        this.expiresAt = expiresAt;
        this.createdByUserId = createdByUserId;
    }

    public Long getTenantId() {
        return tenantId;
    }

    public String getEmail() {
        return email;
    }

    public String getDisplayName() {
        return displayName;
    }

    public UserRole getRole() {
        return role;
    }

    public OffsetDateTime getExpiresAt() {
        return expiresAt;
    }

    public OffsetDateTime getAcceptedAt() {
        return acceptedAt;
    }

    public void accept(OffsetDateTime now) {
        acceptedAt = now;
    }
}
