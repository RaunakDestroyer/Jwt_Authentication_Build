package com.jwtAuthenticationBuild.Exception;

/** Thrown when an access or refresh token is missing, malformed, expired, revoked or reused. Maps to HTTP 401. */
public class InvalidTokenException extends RuntimeException {

    public InvalidTokenException(String message) {
        super(message);
    }
}
