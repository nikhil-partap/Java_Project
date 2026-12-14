package com.campusmarketplace.exception;

/**
 * Base checked exception for API errors. Carries an HTTP status code so Router
 * can convert any thrown service exception into a {"error": "..."} JSON response.
 */
public class ApiException extends Exception {

    private final int status;

    public ApiException(int status, String message) {
        super(message);
        this.status = status;
    }

    public int getStatus() {
        return status;
    }
}
