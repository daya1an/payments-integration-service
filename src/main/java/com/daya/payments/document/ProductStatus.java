package com.daya.payments.document;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDateTime;

@Data
@AllArgsConstructor
@NoArgsConstructor
@Document(collection = "product_status")
public class ProductStatus {

    @Id
    private Long vehicleId;

    private Boolean isAvailable;

    private String currentBookingId;

    private LocalDateTime bookingExpiryDate;

    private LocalDateTime lastUpdated;
}
