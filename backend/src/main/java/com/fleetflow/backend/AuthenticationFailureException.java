package com.fleetflow.backend;

public class AuthenticationFailureException extends RuntimeException {

    public AuthenticationFailureException() {
        super("Invalid email or password.");
    }
}
