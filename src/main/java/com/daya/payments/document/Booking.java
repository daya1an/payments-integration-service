package com.daya.payments.document;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.annotation.Id;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

@Data
@AllArgsConstructor
@NoArgsConstructor
@Document(collection = "bookings")
public class Booking {

    @Id
    private String bookingId;

    private Long vehicleId;
    private String vehicleName;

    private String customerId;
    private String customerName;
    private String customerEmail;
    private String customerPhone;

    private LocalDate bookingDate;
    private LocalTime bookingTime;

    private Long advanceAmount;
    private Long totalVehiclePrice;

    private BookingStatus bookingStatus;
    private PaymentStatus paymentStatus;

    private String paymentIntentId;
    private String sessionId;
    private String transactionId;

    private String calendarEventId;

    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private String updatedBy;

    private String cancellationReason;
    private LocalDateTime refundProcessedAt;

    private Boolean isActive;

    // Enums
    public enum BookingStatus {
        PENDING,
        CONFIRMED,
        CANCELLED
    }

    public enum PaymentStatus {
        PENDING,
        COMPLETED,
        FAILED,
        REFUNDED
    }
}