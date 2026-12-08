package org.delcom.proyek.domain.exception;

/**
 * Base checked exception for domain and business-rule errors.
 */
public class DomainException extends Exception {

    public DomainException(String message) {
        super(message);
    }

    public DomainException(String message, Throwable cause) {
        super(message, cause);
    }
}
