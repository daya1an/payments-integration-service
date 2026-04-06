package com.daya.payments.dto;

import lombok.*;

import java.time.LocalDate;
import java.time.LocalTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BookingRequest {
    private Long vehicleId;
    private String vehicleName;

    private String customerId;
    private String customerName;
    private String customerEmail;
    private String customerPhone;

    private LocalDate bookingDate;
    private LocalTime bookingTime;

    private Long totalVehiclePrice;
}
