package com.daya.payments.service.impl;

import com.daya.payments.document.RefundRecord;
import com.daya.payments.events.BookingCancelledEvent;
import com.daya.payments.repository.RefundRecordRepository;
import com.daya.payments.repository.ProductStatusRepository;
import com.daya.payments.service.BookingService;
import com.daya.payments.service.CalendarService;
import com.daya.payments.service.EmailService;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.stereotype.Service;
import com.daya.payments.repository.BookingRepository;
import com.daya.payments.document.Booking;
import com.daya.payments.document.ProductStatus;
import com.daya.payments.dto.BookingRequest;
import com.daya.payments.dto.BookingResponse;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import static org.springframework.data.mongodb.core.query.Criteria.where; // where() is a static method inside Criteria, not directly available unless you use static import
import org.springframework.cache.annotation.Cacheable;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class BookingServiceImpl implements BookingService {

    private final BookingRepository bookingRepository;
    private final MongoTemplate mongoTemplate;
    private final CalendarService calendarService;
    private final EmailService emailService;
    private final RefundRecordRepository refundRepository;
    private final ProductStatusRepository vehicleStatusRepository;
    private final ApplicationEventPublisher eventPublisher;

    private static final int BOOKING_HOLD_MINUTES = 15;

    /// ======================== Create Booking with Atomic Lock ========================
    public BookingResponse createBooking(BookingRequest request) {

        validateRequest(request);

        Long advanceAmount = calculateAdvance(request.getTotalVehiclePrice());

        Booking booking = buildBooking(request, advanceAmount);

        boolean locked = lockVehicle(request.getVehicleId(), booking.getBookingId());

        if (!locked) {
            throw new RuntimeException("Vehicle is already booked or in process");
        }

        bookingRepository.save(booking);

        return BookingResponse.builder()
                .bookingId(booking.getBookingId())
                .advanceAmount(advanceAmount)
                .totalVehiclePrice(request.getTotalVehiclePrice())
                .build();
    }

    // =========================
    // Atomic Lock Method
    // =========================
    private boolean lockVehicle(Long vehicleId, String bookingId) {

        Query query = new Query(
                where("_id").is(vehicleId)
                        .and("isAvailable").is(true)
        );

        Update update = new Update()
                .set("isAvailable", false)
                .set("currentBookingId", bookingId)
                .set("bookingExpiryDate", LocalDateTime.now().plusMinutes(BOOKING_HOLD_MINUTES))
                .set("lastUpdated", LocalDateTime.now());

        // findAndModify returns null if no document matched
        ProductStatus updated = mongoTemplate.findAndModify(query, update, ProductStatus.class);

        return updated != null;
    }

    // =========================
    // Helper Methods
    // =========================

    private Booking buildBooking(BookingRequest request, Long advanceAmount) {
        Booking booking = new Booking();

        booking.setBookingId(UUID.randomUUID().toString());

        booking.setVehicleId(request.getVehicleId());
        booking.setVehicleName(request.getVehicleName());

        booking.setCustomerId(request.getCustomerId());
        booking.setCustomerName(request.getCustomerName());
        booking.setCustomerEmail(request.getCustomerEmail());
        booking.setCustomerPhone(request.getCustomerPhone());

        booking.setBookingDate(request.getBookingDate());
        booking.setBookingTime(request.getBookingTime());

        booking.setAdvanceAmount(advanceAmount);
        booking.setTotalVehiclePrice(request.getTotalVehiclePrice());

        booking.setBookingStatus(Booking.BookingStatus.PENDING);
        booking.setPaymentStatus(Booking.PaymentStatus.PENDING);

        booking.setCreatedAt(LocalDateTime.now());
        booking.setUpdatedAt(LocalDateTime.now());

        return booking;
    }

    private Long calculateAdvance(Long totalPrice) {
        return totalPrice / 100; // 1% of the vehicle price as advance
    }

    private void validateRequest(BookingRequest request) {

        if (request.getVehicleId() == null) {
            throw new IllegalArgumentException("VehicleId is required");
        }

        if (!StringUtils.hasText(request.getCustomerEmail())) {
            throw new IllegalArgumentException("Customer email is required");
        }

        if (request.getTotalVehiclePrice() == null || request.getTotalVehiclePrice() <= 0) {
            throw new IllegalArgumentException("Invalid vehicle price");
        }

        if (request.getBookingDate() == null || request.getBookingTime() == null) {
            throw new IllegalArgumentException("Booking date and time are required");
        }
    }

    /// ======================== Confirm Booking with Idempotency and Safety ========================

    @Transactional
    public BookingResponse confirmBooking(String sessionId, String paymentIntentId) {

        if (!StringUtils.hasText(sessionId)) {
            throw new IllegalArgumentException("SessionId is required");
        }

        Booking booking = bookingRepository.findBySessionId(sessionId)
                .orElseThrow(() -> new RuntimeException("Booking not found"));

        if (booking.getPaymentStatus() == Booking.PaymentStatus.COMPLETED) {
            return buildResponse(booking);
        }

        booking.setPaymentStatus(Booking.PaymentStatus.COMPLETED);
        booking.setBookingStatus(Booking.BookingStatus.CONFIRMED);
        booking.setPaymentIntentId(paymentIntentId);
        booking.setUpdatedAt(LocalDateTime.now());

        bookingRepository.save(booking);

        confirmVehicleLock(booking.getVehicleId(), booking.getBookingId());

        String calendarEventId = calendarService.createEvent(booking);
        booking.setCalendarEventId(calendarEventId);

        emailService.sendBookingConfirmation(booking);

        bookingRepository.save(booking);

        return buildResponse(booking);
    }

    // =========================
    // Vehicle Lock Confirmation (Atomic Safety)
    // =========================
    private void confirmVehicleLock(Long vehicleId, String bookingId) {

        Query query = new Query(
                where("_id").is(vehicleId)
                        .and("currentBookingId").is(bookingId)
        );

        Update update = new Update()
                .set("isAvailable", false)
                .set("bookingExpiryDate", null)
                .set("lastUpdated", LocalDateTime.now());

        mongoTemplate.updateFirst(query, update, ProductStatus.class);
    }

    // =========================
    // Helper
    // =========================
    private BookingResponse buildResponse(Booking booking) {
        return BookingResponse.builder()
                .bookingId(booking.getBookingId())
                .advanceAmount(booking.getAdvanceAmount())
                .totalVehiclePrice(booking.getTotalVehiclePrice())
                .build();
    }

    /// ======================== Get Booking Details ========================
    @Cacheable(value = "bookings", key = "#bookingId")
    public BookingResponse getBookingById(String bookingId) {

        if (!StringUtils.hasText(bookingId)) {
            throw new IllegalArgumentException("BookingId is required");
        }

        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new RuntimeException("Booking not found"));

        ProductStatus vehicleStatus = vehicleStatusRepository
                .findById(booking.getVehicleId())
                .orElse(null);

        RefundRecord refundRecord = refundRepository
                .findByBookingId(bookingId)
                .orElse(null);

        return mapToDetailsResponse(booking, vehicleStatus, refundRecord);
    }

    private BookingResponse buildFullResponse(Booking booking) {
        return mapToDetailsResponse(
                booking,
                vehicleStatusRepository.findById(booking.getVehicleId()).orElse(null),
                refundRepository.findByBookingId(booking.getBookingId()).orElse(null)
        );
    }
    private BookingResponse mapToDetailsResponse(
            Booking booking,
            ProductStatus vehicleStatus,
            RefundRecord refundRecord
    ) {

        return BookingResponse.builder()
                .bookingId(booking.getBookingId())

                .vehicleId(booking.getVehicleId())
                .vehicleName(booking.getVehicleName())
                .isVehicleAvailable(vehicleStatus != null ? vehicleStatus.getIsAvailable() : null)

                .customerId(booking.getCustomerId())
                .customerName(booking.getCustomerName())
                .customerEmail(booking.getCustomerEmail())
                .customerPhone(booking.getCustomerPhone())

                .bookingDate(booking.getBookingDate())
                .bookingTime(booking.getBookingTime())

                .advanceAmount(booking.getAdvanceAmount())
                .totalVehiclePrice(booking.getTotalVehiclePrice())

                .bookingStatus(booking.getBookingStatus())
                .paymentStatus(booking.getPaymentStatus())

                .paymentIntentId(booking.getPaymentIntentId())
                .sessionId(booking.getSessionId())
                .transactionId(booking.getTransactionId())

                .calendarEventId(booking.getCalendarEventId())

                .refundAmount(refundRecord != null ? refundRecord.getRefundAmount() : null)
                .refundStatus(refundRecord != null ? refundRecord.getRefundStatus() : null)

                // Audit
                .createdAt(booking.getCreatedAt())
                .updatedAt(booking.getUpdatedAt())

                // Optional
                .cancellationReason(booking.getCancellationReason())
                .refundProcessedAt(booking.getRefundProcessedAt())

                .isActive(false)
                .build();
    }

    /// ======================== Get Customer Bookings with Optional Date Filter ========================
    public List<BookingResponse> getCustomerBookings(
            String customerEmail,
            LocalDate startDate,
            LocalDate endDate
    ) {

        if (!StringUtils.hasText(customerEmail)) {
            throw new IllegalArgumentException("Customer email is required");
        }

        List<Booking> bookings;

        if (startDate != null && endDate != null) {
            bookings = bookingRepository
                    .findByCustomerEmailAndBookingDateBetween(customerEmail, startDate, endDate);
        } else {
            bookings = bookingRepository
                    .findByCustomerEmail(customerEmail);
        }

        return bookings.stream()
                .map(b -> {
                    ProductStatus vs = vehicleStatusRepository.findById(b.getVehicleId()).orElse(null);
                    RefundRecord rr = refundRepository.findByBookingId(b.getBookingId()).orElse(null);
                    return mapToDetailsResponse(b, vs, rr);
                })
                .collect(Collectors.toList());
    }

    /// ======================== Get Customer Bookings with Pagination and Caching ========================
    @Cacheable(value = "customerBookings", key = "#customerEmail + '-' + #startDate + '-' + #endDate + '-' + #pageable.pageNumber")
    public Page<BookingResponse> getCustomerBookings(
            String customerEmail,
            LocalDate startDate,
            LocalDate endDate,
            Pageable pageable
    ) {

        if (!StringUtils.hasText(customerEmail)) {
            throw new IllegalArgumentException("Customer email is required");
        }

        Page<Booking> bookingPage;

        if (startDate != null && endDate != null) {
            bookingPage = bookingRepository
                    .findByCustomerEmailAndBookingDateBetween(customerEmail, startDate, endDate, pageable);
        } else {
            bookingPage = bookingRepository
                    .findByCustomerEmail(customerEmail, pageable);
        }

        List<Booking> bookings = bookingPage.getContent();

        List<Long> vehicleIds = bookings.stream()
                .map(Booking::getVehicleId)
                .distinct()
                .collect(Collectors.toList());

        Map<Long, ProductStatus> vehicleMap = vehicleStatusRepository
                .findAllById(vehicleIds)
                .stream()
                .collect(Collectors.toMap(ProductStatus::getVehicleId, v -> v));

        List<String> bookingIds = bookings.stream()
                .map(Booking::getBookingId)
                .collect(Collectors.toList());

        Map<String, RefundRecord> refundMap = refundRepository
                .findByBookingIdIn(bookingIds)
                .stream()
                .collect(Collectors.toMap(RefundRecord::getBookingId, r -> r));

        List<BookingResponse> responseList = bookings.stream()
                .map(b -> mapToDetailsResponse(
                        b,
                        vehicleMap.get(b.getVehicleId()),
                        refundMap.get(b.getBookingId())
                ))
                .collect(Collectors.toList());

        return new PageImpl<>(responseList, pageable, bookingPage.getTotalElements());
    }

    /// ======================== Get All Active Bookings with Pagination and Caching ========================
    @Cacheable(value = "activeBookings", key = "#statuses + '-' + #pageable.pageNumber")
    public Page<BookingResponse> getAllActiveBookings(
            List<Booking.BookingStatus> statuses,
            Pageable pageable
    ) {

        if (statuses == null || statuses.isEmpty()) {
            statuses = List.of(
                    Booking.BookingStatus.PENDING,
                    Booking.BookingStatus.CONFIRMED
            );
        }

        Page<Booking> bookingPage = bookingRepository
                .findByBookingStatusIn(statuses, pageable);

        List<Booking> bookings = bookingPage.getContent();

        if (bookings.isEmpty()) {
            return new PageImpl<>(Collections.emptyList(), pageable, 0);
        }

        List<Long> vehicleIds = bookings.stream()
                .map(Booking::getVehicleId)
                .distinct()
                .collect(Collectors.toList());

        Map<Long, ProductStatus> vehicleMap = vehicleStatusRepository
                .findAllById(vehicleIds)
                .stream()
                .collect(Collectors.toMap(ProductStatus::getVehicleId, v -> v));

        List<String> bookingIds = bookings.stream()
                .map(Booking::getBookingId)
                .collect(Collectors.toList());

        Map<String, RefundRecord> refundMap = refundRepository
                .findByBookingIdIn(bookingIds)
                .stream()
                .collect(Collectors.toMap(RefundRecord::getBookingId, r -> r));

        List<BookingResponse> responseList = bookings.stream()
                .map(b -> mapToDetailsResponse(
                        b,
                        vehicleMap.get(b.getVehicleId()),
                        refundMap.get(b.getBookingId())
                ))
                .collect(Collectors.toList());

        return new PageImpl<>(responseList, pageable, bookingPage.getTotalElements());
    }

    /// ======================== Update Booking Status with Validation and Business Logic ========================
    public BookingResponse updateBookingStatus(
            String bookingId,
            Booking.BookingStatus newStatus
    ) {

        // 1. Validate input
        if (!StringUtils.hasText(bookingId)) {
            throw new IllegalArgumentException("BookingId is required");
        }

        if (newStatus == null) {
            throw new IllegalArgumentException("New status is required");
        }

        // 2. Fetch booking
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new RuntimeException("Booking not found"));

        Booking.BookingStatus currentStatus = booking.getBookingStatus();

        // 3. Idempotency
        if (currentStatus == newStatus) {
            return mapToDetailsResponse(
                    booking,
                    vehicleStatusRepository.findById(booking.getVehicleId()).orElse(null),
                    refundRepository.findByBookingId(bookingId).orElse(null)
            );
        }

        // 4. Validate transition
        validateStatusTransition(currentStatus, newStatus);

        // 5. Apply business logic
        switch (newStatus) {

            case CONFIRMED:
                handleConfirmation(booking);
                break;

            case CANCELLED:
                handleCancellation(booking);
                break;

            case PENDING:
                throw new IllegalStateException("Cannot revert to PENDING");
        }

        // 6. Update booking
        booking.setBookingStatus(newStatus);
        booking.setUpdatedAt(LocalDateTime.now());

        bookingRepository.save(booking);

        // 7. Return updated response
        return mapToDetailsResponse(
                booking,
                vehicleStatusRepository.findById(booking.getVehicleId()).orElse(null),
                refundRepository.findByBookingId(bookingId).orElse(null)
        );
    }

    private void validateStatusTransition(
            Booking.BookingStatus current,
            Booking.BookingStatus next
    ) {

        if (current == Booking.BookingStatus.CANCELLED) {
            throw new IllegalStateException("Cannot modify a cancelled booking");
        }

        if (current == Booking.BookingStatus.CONFIRMED
                && next == Booking.BookingStatus.PENDING) {
            throw new IllegalStateException("Invalid transition");
        }
    }

    private void handleCancellation(Booking booking) {

        // 1. Release vehicle (atomic)
        Query query = new Query(
                where("_id").is(booking.getVehicleId())
                        .and("currentBookingId").is(booking.getBookingId())
        );

        Update update = new Update()
                .set("isAvailable", true)
                .set("currentBookingId", null)
                .set("bookingExpiryDate", null)
                .set("lastUpdated", LocalDateTime.now());

        mongoTemplate.updateFirst(query, update, ProductStatus.class);

        // 2. Trigger refund if payment completed
        if (booking.getPaymentStatus() == Booking.PaymentStatus.COMPLETED) {
//            refundService.processRefund(booking); need to move it to stripe/razor pay
        }

        // 3. Set cancellation reason (optional placeholder)
        booking.setCancellationReason("Cancelled by system/admin");
    }

    private void handleConfirmation(Booking booking) {

        if (booking.getPaymentStatus() != Booking.PaymentStatus.COMPLETED) {
            throw new IllegalStateException("Payment not completed");
        }

        // Ensure vehicle is locked correctly
        Query query = new Query(
                where("_id").is(booking.getVehicleId())
                        .and("currentBookingId").is(booking.getBookingId())
        );

        Update update = new Update()
                .set("isAvailable", false)
                .set("bookingExpiryDate", null)
                .set("lastUpdated", LocalDateTime.now());

        mongoTemplate.updateFirst(query, update, ProductStatus.class);
    }

    private void publishEvent(Booking booking, Booking.BookingStatus status) {
        if (status == Booking.BookingStatus.CONFIRMED || status == Booking.BookingStatus.CANCELLED) {
            eventPublisher.publishEvent(new BookingCancelledEvent(booking));
        }
    }


}
