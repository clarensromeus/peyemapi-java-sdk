package io.peyemapi;

/**
 * Exception thrown when the PeyemAPI returns an error response.
 */
public class PeyemException extends RuntimeException {

    private final int statusCode;

    public PeyemException(String message) {
        super(message);
        this.statusCode = 0;
    }

    public PeyemException(String message, int statusCode) {
        super(message);
        this.statusCode = statusCode;
    }

    public PeyemException(String message, Throwable cause) {
        super(message, cause);
        this.statusCode = 0;
    }

    /**
     * @return HTTP status code from the API response, or 0 if not applicable
     */
    public int getStatusCode() {
        return statusCode;
    }
}
