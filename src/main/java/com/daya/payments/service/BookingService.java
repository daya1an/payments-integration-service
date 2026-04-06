package com.daya.payments.service;

import com.daya.payments.document.Booking;
import com.daya.payments.dto.BookingRequest;
import com.daya.payments.dto.BookingResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.time.LocalDate;
import java.util.List;

public interface BookingService {

    BookingResponse createBooking(BookingRequest request);

    BookingResponse confirmBooking(String sessionId, String paymentIntentId);

    BookingResponse getBookingById(String bookingId);

    List<BookingResponse> getCustomerBookings(
            String customerEmail,
            LocalDate startDate,
            LocalDate endDate
    );

    Page<BookingResponse> getCustomerBookings(
            String customerEmail,
            LocalDate startDate,
            LocalDate endDate,
            Pageable pageable
    );

    Page<BookingResponse> getAllActiveBookings(
            List<Booking.BookingStatus> statuses,
            Pageable pageable
    );

    BookingResponse updateBookingStatus(
            String bookingId,
            Booking.BookingStatus newStatus
    );


}
