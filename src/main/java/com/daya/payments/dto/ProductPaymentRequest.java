package com.daya.payments.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class ProductPaymentRequest {

    private Long amount;

    private Long productQuantity;

    private String productName;

    private String currency;
}
