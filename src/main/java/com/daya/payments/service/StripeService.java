package com.daya.payments.service;

import com.daya.payments.dto.BookingRequest;
import com.daya.payments.dto.ProductPaymentRequest;
import com.daya.payments.dto.RefundResponse;
import com.daya.payments.dto.StripeResponse;

public interface StripeService {

    StripeResponse checkout(ProductPaymentRequest paymentRequest);

    String createBookingCheckoutSession(BookingRequest request);

    RefundResponse refundAdvancePayment(
            String paymentIntentId,
            Long refundAmount,
            String reason
    );

    RefundResponse getRefundStatus(String refundId);
}
