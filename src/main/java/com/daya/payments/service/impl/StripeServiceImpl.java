package com.daya.payments.service.impl;

import com.daya.payments.dto.ProductPaymentRequest;
import com.daya.payments.dto.StripeResponse;
import com.daya.payments.service.StripeService;
import com.stripe.Stripe;
import com.stripe.exception.StripeException;
import com.stripe.model.checkout.Session;
import com.stripe.param.checkout.SessionCreateParams;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class StripeServiceImpl implements StripeService {

    private final String stripePublishableApiKey;
    private final String stripeSecretApiKey;

    public StripeServiceImpl(
            @Value("${stripe.publishable.api.key}") String stripePublishableApiKey,
            @Value("${stripe.secret.api.key}") String stripeSecretApiKey) {
        this.stripePublishableApiKey = stripePublishableApiKey;
        this.stripeSecretApiKey = stripeSecretApiKey;
    }

    @Override
    public StripeResponse checkout(ProductPaymentRequest paymentRequest) {
        log.info("Processing payment with Stripe for request: {}", paymentRequest);

        // Set the Stripe API key (use the injected secret key)
        Stripe.apiKey = stripeSecretApiKey;

        try {
            // Build line items for the checkout session
            // Assuming 'amount' is the price per item in cents, 'quantity' is the number of items
            SessionCreateParams.LineItem lineItem = SessionCreateParams.LineItem.builder()
                    .setPriceData(SessionCreateParams.LineItem.PriceData.builder()
                            .setCurrency(paymentRequest.getCurrency() == null ? "USD" : paymentRequest.getCurrency())  // e.g., "usd"
                            .setProductData(SessionCreateParams.LineItem.PriceData.ProductData.builder()
                                    .setName(paymentRequest.getProductName())
                                    .build())
                            .setUnitAmount(paymentRequest.getAmount())  // Price in cents(amount/100) or minimum 10k INR
                            .build())
                    .setQuantity(paymentRequest.getProductQuantity())
                    .build();

            // Create session parameters
            SessionCreateParams params = SessionCreateParams.builder()
                    .setMode(SessionCreateParams.Mode.PAYMENT)  // For one-time payments
                    .setSuccessUrl("http://localhost:8080/success")  // Redirect after success (customize)
                    .setCancelUrl("http://localhost:8080/cancel")    // Redirect after cancel (customize)
                    .addLineItem(lineItem)
                    .build();

            // Create the session
            Session session = Session.create(params);

            // Return response with session details
            return StripeResponse.builder()
                    .status("success")
                    .message("Checkout session created successfully")
                    .sessionId(session.getId())
                    .sessionUrl(session.getUrl())
                    .build();

        } catch (StripeException e) {
            log.error("Stripe checkout failed: {}", e.getMessage(), e);
            return StripeResponse.builder()
                    .status("error")
                    .message("Payment processing failed: " + e.getMessage())
                    .build();
        } catch (Exception e) {
            log.error("Unexpected error during checkout: {}", e.getMessage(), e);
            return StripeResponse.builder()
                    .status("error")
                    .message("An unexpected error occurred")
                    .build();
        }
    }
}
