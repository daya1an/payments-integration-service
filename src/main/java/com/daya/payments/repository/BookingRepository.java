package com.daya.payments.repository;

import com.daya.payments.document.Booking;
import com.daya.payments.document.RefundRecord;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface BookingRepository extends MongoRepository<Booking, String> {

    Optional<Booking> findBySessionId(String sessionId);

    List<Booking> findByCustomerEmail(String customerEmail);

    List<Booking> findByCustomerEmailAndBookingDateBetween(
            String customerEmail,
            LocalDate startDate,
            LocalDate endDate
    );
    Page<Booking> findByCustomerEmail(String customerEmail, Pageable pageable);

    Page<Booking> findByCustomerEmailAndBookingDateBetween(
            String customerEmail,
            LocalDate startDate,
            LocalDate endDate,
            Pageable pageable
    );

    Page<Booking> findByBookingStatusIn(
            List<Booking.BookingStatus> statuses,
            Pageable pageable
    );

    List<Booking> findByBookingStatusAndCreatedAtBefore(
            Booking.BookingStatus status,
            LocalDateTime cutoffTime
    );

    Optional<Booking> findByPaymentIntentId(String paymentIntentId);


}
