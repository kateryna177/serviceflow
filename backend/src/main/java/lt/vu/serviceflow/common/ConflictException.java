package lt.vu.serviceflow.common;

/** The request is valid but clashes with existing data (for example a duplicate code): HTTP 409. */
public class ConflictException extends RuntimeException {
    public ConflictException(String message) {
        super(message);
    }
}
