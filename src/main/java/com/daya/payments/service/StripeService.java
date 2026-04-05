package com.daya.payments.service;

import com.daya.payments.dto.ProductPaymentRequest;
import com.daya.payments.dto.StripeResponse;

public interface StripeService {

    public StripeResponse checkout(ProductPaymentRequest paymentRequest);
}
