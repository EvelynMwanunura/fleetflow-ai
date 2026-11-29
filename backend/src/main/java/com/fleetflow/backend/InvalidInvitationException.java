package com.fleetflow.backend;

public class InvalidInvitationException extends RuntimeException {

    public InvalidInvitationException() {
        super("Invitation is invalid, expired, or already accepted.");
    }
}
