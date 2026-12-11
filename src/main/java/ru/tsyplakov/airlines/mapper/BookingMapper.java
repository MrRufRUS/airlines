package ru.tsyplakov.airlines.mapper;

import org.springframework.stereotype.Component;
import ru.tsyplakov.airlines.domain.Booking;
import ru.tsyplakov.airlines.domain.Flight;
import ru.tsyplakov.airlines.domain.User;
import ru.tsyplakov.airlines.dto.booking.BookingCreateRequest;
import ru.tsyplakov.airlines.dto.booking.BookingResponse;
import ru.tsyplakov.airlines.dto.booking.BookingUpdateRequest;

@Component
public class BookingMapper implements ToResponseMapper<Booking, BookingResponse> {

    public Booking toEntity(BookingCreateRequest bookingCreateRequest, User user, Flight flight) {
        return new Booking(
                user,
                flight,
                bookingCreateRequest.seatNumber(),
                bookingCreateRequest.serviceClass(),
                bookingCreateRequest.price());
    }

    @Override
    public BookingResponse toResponse(Booking entity) {
        return new BookingResponse(
                entity.getId(),
                entity.getUser().getId(),
                entity.getFlight().getId(),
                entity.getSeatNumber(),
                entity.getServiceClass(),
                entity.getPrice(),
                entity.getBookingStatus(),
                entity.getBookedAt());
    }

    public Booking updateEntity(Booking booking, BookingUpdateRequest bookingUpdateRequest) {
        if (bookingUpdateRequest.seatNumber() != null) {
            booking.setSeatNumber(bookingUpdateRequest.seatNumber());
        }
        if (bookingUpdateRequest.serviceClass() != null) {
            booking.setServiceClass(bookingUpdateRequest.serviceClass());
        }
        if (bookingUpdateRequest.price() != null) {
            booking.setPrice(bookingUpdateRequest.price());
        }
        if (bookingUpdateRequest.status() != null) {
            booking.setBookingStatus(bookingUpdateRequest.status());
        }
        return booking;
    }
}
