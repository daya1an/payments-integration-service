package com.daya.payments.controller;

import com.daya.payments.jobs.BookingJobs;
import com.daya.payments.jobs.StripeJobs;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin/jobs")
@RequiredArgsConstructor
public class JobsController {

    private final BookingJobs bookingJobs;
    private final StripeJobs stripeJobs;

    /**
     * Trigger expiry of old pending bookings
     */
    @PostMapping("/expire-bookings")
    public ResponseEntity<String> expireOldBookings() {

        bookingJobs.expireOldPendingBookings();

        return ResponseEntity.ok("Expired old pending bookings successfully");
    }

    /**
     * Trigger retry of failed refunds
     */
    @PostMapping("/retry-refunds")
    public ResponseEntity<String> retryFailedRefunds() {

        stripeJobs.retryFailedRefunds();

        return ResponseEntity.ok("Retry of failed refunds triggered successfully");
    }
}
