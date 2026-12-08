package org.delcom.proyek.domain.exception;

/**
 * Thrown when a requested entity cannot be found.
 */
public class EntityNotFoundException extends DomainException {

    public EntityNotFoundException(String message) {
        super(message);
    }
}
