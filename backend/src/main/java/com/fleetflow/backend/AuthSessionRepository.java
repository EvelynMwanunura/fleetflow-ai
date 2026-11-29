package com.fleetflow.backend;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;

public interface AuthSessionRepository extends JpaRepository<AuthSession, String> {

    @Modifying
    @Query("""
            update AuthSession session
            set session.revokedAt = :now
            where session.tokenId = :tokenId and session.revokedAt is null
            """)
    int revoke(@Param("tokenId") String tokenId, @Param("now") OffsetDateTime now);

    @Modifying
    @Query(value = """
            UPDATE auth_sessions
            SET revoked_at = CURRENT_TIMESTAMP
            WHERE revoked_at IS NULL
              AND user_id IN (
                  SELECT id FROM app_users WHERE tenant_id = :tenantId
              )
            """, nativeQuery = true)
    int revokeTenantSessions(@Param("tenantId") Long tenantId);

    @Query(value = """
            SELECT COUNT(*) > 0
            FROM auth_sessions session
            JOIN app_users app_user ON app_user.id = session.user_id
            LEFT JOIN tenants tenant ON tenant.id = app_user.tenant_id
            WHERE session.token_id = :tokenId
              AND session.revoked_at IS NULL
              AND session.expires_at > :now
              AND app_user.active = TRUE
              AND (app_user.tenant_id IS NULL OR tenant.active = TRUE)
            """, nativeQuery = true)
    boolean isActive(@Param("tokenId") String tokenId,
                     @Param("now") OffsetDateTime now);
}
