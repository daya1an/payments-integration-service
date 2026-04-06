package com.daya.payments.document;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDateTime;

@Data
@AllArgsConstructor @NoArgsConstructor
@Document(collection = "refund_records")
public class RefundRecord {

    @Id
    private String refundId;

    private String bookingId;
    private String paymentIntentId;

    private Long originalAmount;
    private Long refundAmount;

    private RefundStatus refundStatus;
    private String refundFailureReason;

    private String stripeRefundId;
    private String refundReason;

    private String processedBy;

    private LocalDateTime processedAt;
    private LocalDateTime completedAt;

    public enum RefundStatus {
        PENDING,
        SUCCEEDED,
        FAILED
    }
}