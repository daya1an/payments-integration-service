package com.daya.payments.dto;

import com.daya.payments.document.Booking;
import com.daya.payments.document.RefundRecord;
import lombok.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BookingResponse {
    private String bookingId;

    // Vehicle
    private Long vehicleId;
    private String vehicleName;
    private Boolean isVehicleAvailable;

    // Customer
    private String customerId;
    private String customerName;
    private String customerEmail;
    private String customerPhone;

    // Booking Info
    private LocalDate bookingDate;
    private LocalTime bookingTime;

    // Pricing
    private Long advanceAmount;
    private Long totalVehiclePrice;

    // Status
    private Booking.BookingStatus bookingStatus;
    private Booking.PaymentStatus paymentStatus;

    // Payment
    private String paymentIntentId;
    private String sessionId;
    private String transactionId;

    // Calendar
    private String calendarEventId;

    // Refund Info
    private Long refundAmount;
    private RefundRecord.RefundStatus refundStatus;

    // Audit
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private String updatedBy;

    // Optional
    private String cancellationReason;
    private LocalDateTime refundProcessedAt;

    private Boolean isActive;
}