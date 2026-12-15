package ru.tsyplakov.airlines.exception;

public class InvalidSortException extends RuntimeException {

    public InvalidSortException(String property) {
        super(
                "Invalid sort property '"
                        + property
                        + "'. Use sort=property,asc or sort=property,desc.");
    }
}
