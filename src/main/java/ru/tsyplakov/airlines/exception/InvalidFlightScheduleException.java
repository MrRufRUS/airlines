package ru.tsyplakov.airlines.exception;

public class InvalidFlightScheduleException extends RuntimeException {

    public InvalidFlightScheduleException() {
        super("Arrival time must be after departure time.");
    }
}
