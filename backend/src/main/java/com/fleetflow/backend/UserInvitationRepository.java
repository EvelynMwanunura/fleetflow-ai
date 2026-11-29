package com.fleetflow.backend;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserInvitationRepository
        extends JpaRepository<UserInvitation, String> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select invitation from UserInvitation invitation "
            + "where invitation.tokenHash = :tokenHash")
    java.util.Optional<UserInvitation> findByIdForUpdate(
            @Param("tokenHash") String tokenHash);
}
