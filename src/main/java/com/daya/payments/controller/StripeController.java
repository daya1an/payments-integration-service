package com.daya.payments.controller;

import com.daya.payments.dto.ProductPaymentRequest;
import com.daya.payments.dto.StripeResponse;
import com.daya.payments.service.StripeService;
import org.springframework.http.RequestEntity;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/stripe")
public class StripeController {

    private StripeService stripeService;

    public StripeController(StripeService stripeService) {
        this.stripeService = stripeService;
    }

    @PostMapping("/checkout")
    public ResponseEntity<StripeResponse> productCheckout(@RequestBody ProductPaymentRequest productPaymentRequest){
        return ResponseEntity.ok(stripeService.checkout(productPaymentRequest));
    }
}
