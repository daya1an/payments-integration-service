package com.daya.payments.dto;

import lombok.*;

@Data
@Builder
public class RefundResponse {
    private String refundId;
    private String status;
}