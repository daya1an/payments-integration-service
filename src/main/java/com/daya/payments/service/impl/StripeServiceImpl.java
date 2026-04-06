package com.daya.payments.service.impl;

import com.daya.payments.document.Booking;
import com.daya.payments.document.RefundRecord;
import com.daya.payments.document.ProductStatus;
import com.daya.payments.dto.*;
import com.daya.payments.repository.BookingRepository;
import com.daya.payments.repository.ProductStatusRepository;
import com.daya.payments.repository.RefundRecordRepository;
import com.daya.payments.service.BookingService;
import com.daya.payments.service.StripeService;
import com.stripe.Stripe;
import com.stripe.exception.StripeException;
import com.stripe.model.Refund;
import com.stripe.model.checkout.Session;
import com.stripe.net.RequestOptions;
import com.stripe.param.RefundCreateParams;
import com.stripe.param.checkout.SessionCreateParams;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.springframework.data.mongodb.core.query.Criteria.where;

@Slf4j
@Service
public class StripeServiceImpl implements StripeService {

    private final String stripePublishableApiKey;
    private final String stripeSecretApiKey;

    private final BookingService bookingService;
    private final BookingRepository bookingRepository;
    private final RefundRecordRepository refundRepository;
    private final ProductStatusRepository productStatusRepository;
    private final MongoTemplate mongoTemplate;

    public StripeServiceImpl(
            @Value("${stripe.publishable.api.key}") String stripePublishableApiKey,
            @Value("${stripe.secret.api.key}") String stripeSecretApiKey,
            BookingService bookingService, BookingRepository bookingRepository, RefundRecordRepository refundRepository, ProductStatusRepository productStatusRepository, MongoTemplate mongoTemplate) {
        this.stripePublishableApiKey = stripePublishableApiKey;
        this.stripeSecretApiKey = stripeSecretApiKey;
        this.bookingService = bookingService;
        this.bookingRepository = bookingRepository;
        this.refundRepository = refundRepository;
        this.productStatusRepository = productStatusRepository;
        this.mongoTemplate = mongoTemplate;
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

    /// ======================== Create Booking Checkout ========================
    @Override
    public String createBookingCheckoutSession(BookingRequest request) {
        BookingResponse bookingResponse = bookingService.createBooking(request);

        String bookingId = bookingResponse.getBookingId();
        Long advanceAmount = bookingResponse.getAdvanceAmount();

        SessionCreateParams params = SessionCreateParams.builder()
                .setMode(SessionCreateParams.Mode.PAYMENT)
                .setSuccessUrl("http://localhost:8080/api/v1/stripe/booking-success?session_id={CHECKOUT_SESSION_ID}")
                .setCancelUrl("http://localhost:8080/cancel")

                .addLineItem(
                        SessionCreateParams.LineItem.builder()
                                .setQuantity(1L)
                                .setPriceData(
                                        SessionCreateParams.LineItem.PriceData.builder()
                                                .setCurrency("inr")
                                                .setUnitAmount(advanceAmount) // amount in paise
                                                .setProductData(
                                                        SessionCreateParams.LineItem.PriceData.ProductData.builder()
                                                                .setName(request.getVehicleName() + " - Advance Booking")
                                                                .build()
                                                )
                                                .build()
                                )
                                .build()
                )

                .putMetadata("bookingId", bookingId)
                .putMetadata("vehicleId", String.valueOf(request.getVehicleId()))
                .putMetadata("customerEmail", request.getCustomerEmail())

                .build();

        try {
            Session session = Session.create(params);

            Booking booking = bookingRepository.findById(bookingId)
                    .orElseThrow(() -> new RuntimeException("Booking not found"));

            booking.setSessionId(session.getId());
            bookingRepository.save(booking);

            return session.getUrl();

        } catch (Exception e) {
            throw new RuntimeException("Failed to create Stripe session", e);
        }
    }


    @Override
    public RefundResponse refundAdvancePayment(
            String paymentIntentId,
            Long refundAmount,
            String reason
    ) {

        // 1. Fetch booking
        Booking booking = bookingRepository.findByPaymentIntentId(paymentIntentId)
                .orElseThrow(() -> new RuntimeException("Booking not found"));

        // 2. Validate refund amount
        if (refundAmount == null || refundAmount <= 0 ||
                refundAmount > booking.getAdvanceAmount()) {
            throw new IllegalArgumentException("Invalid refund amount");
        }

        // 3. Idempotency check (prevent duplicate refunds)
        Optional<RefundRecord> existingRefundOpt =
                refundRepository.findByBookingId(booking.getBookingId());

        if (existingRefundOpt.isPresent()) {
            RefundRecord existing = existingRefundOpt.get();
            return RefundResponse.builder()
                    .refundId(existing.getStripeRefundId())
                    .status(existing.getRefundStatus().name())
                    .build();
        }

        // 4. Create RefundRecord (PENDING)
        RefundRecord record = new RefundRecord();
        record.setRefundId(UUID.randomUUID().toString());
        record.setBookingId(booking.getBookingId());
        record.setPaymentIntentId(paymentIntentId);
        record.setOriginalAmount(booking.getTotalVehiclePrice());
        record.setRefundAmount(refundAmount);
        record.setRefundStatus(RefundRecord.RefundStatus.PENDING);
        record.setRefundReason(reason);
        record.setProcessedAt(LocalDateTime.now());
        record.setRefundFailureReason(null);

        refundRepository.save(record);

        try {
            // 5. Build Stripe request (metadata + idempotency)
            RefundCreateParams params = RefundCreateParams.builder()
                    .setPaymentIntent(paymentIntentId)
                    .setAmount(refundAmount)
                    .putMetadata("bookingId", booking.getBookingId())
                    .putMetadata("customerEmail", booking.getCustomerEmail())
                    .putMetadata("type", "ADVANCE_REFUND")
                    .build();

            RequestOptions options = RequestOptions.builder()
                    .setIdempotencyKey(paymentIntentId + "-refund-" + refundAmount)
                    .build();

            // 6. Call Stripe API
            Refund refund = Refund.create(params, options);

            // 7. Map Stripe status → internal status
            switch (refund.getStatus()) {
                case "succeeded":
                    record.setRefundStatus(RefundRecord.RefundStatus.SUCCEEDED);
                    break;
                case "pending":
                    record.setRefundStatus(RefundRecord.RefundStatus.PENDING);
                    break;
                default:
                    record.setRefundStatus(RefundRecord.RefundStatus.FAILED);
            }

            // 8. Update success details
            record.setStripeRefundId(refund.getId());
            record.setCompletedAt(LocalDateTime.now());

            // 9. Update booking payment status (only if fully refunded)
            if (record.getRefundStatus() == RefundRecord.RefundStatus.SUCCEEDED
                    && refundAmount.equals(booking.getAdvanceAmount())) {

                booking.setPaymentStatus(Booking.PaymentStatus.REFUNDED);
                bookingRepository.save(booking);
            }

        } catch (com.stripe.exception.StripeException ex) {

            // 10. Handle Stripe failure
            record.setRefundStatus(RefundRecord.RefundStatus.FAILED);
            record.setRefundFailureReason(ex.getMessage());
        }

        // 11. Persist final state
        refundRepository.save(record);

        // 12. Return response
        return RefundResponse.builder()
                .refundId(record.getStripeRefundId())
                .status(record.getRefundStatus().name())
                .build();
    }

    /// ======================== Get Refund Status ========================
    public RefundResponse getRefundStatus(String refundId) {

        // 1. Fetch local record
        RefundRecord record = refundRepository.findById(refundId)
                .orElseThrow(() -> new RuntimeException("Refund not found"));

        try {
            // 2. Fetch from Stripe
            Refund stripeRefund = Refund.retrieve(record.getStripeRefundId());

            // 3. Map Stripe → internal status
            RefundRecord.RefundStatus newStatus;
            switch (stripeRefund.getStatus()) {
                case "succeeded":
                    newStatus = RefundRecord.RefundStatus.SUCCEEDED;
                    break;
                case "pending":
                    newStatus = RefundRecord.RefundStatus.PENDING;
                    break;
                default:
                    newStatus = RefundRecord.RefundStatus.FAILED;
            }

            // 4. Update DB if changed
            if (record.getRefundStatus() != newStatus) {
                record.setRefundStatus(newStatus);
                record.setCompletedAt(LocalDateTime.now());
                refundRepository.save(record);
            }

            // 5. Return response
            return RefundResponse.builder()
                    .refundId(record.getStripeRefundId())
                    .status(record.getRefundStatus().name())
                    .build();

        } catch (StripeException ex) {
            throw new RuntimeException("Stripe error while fetching refund", ex);
        }
    }

    /// ======================== Cancel Booking (with refund) ========================
    public BookingResponse cancelBooking(
            String bookingId,
            String reason,
            String cancelledBy
    ) {

        // 1. Fetch booking
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new RuntimeException("Booking not found"));

        // 2. Idempotency
        if (booking.getBookingStatus() == Booking.BookingStatus.CANCELLED) {
            return buildFullResponse(booking);
        }

        // 3. Update booking
        booking.setBookingStatus(Booking.BookingStatus.CANCELLED);
        booking.setCancellationReason(reason);
        booking.setUpdatedAt(LocalDateTime.now());
        booking.setUpdatedBy(cancelledBy);

        bookingRepository.save(booking);

        // 4. Release vehicle (atomic)
        releaseProduct(booking);

        // 5. Trigger refund (only if payment completed)
        if (booking.getPaymentStatus() == Booking.PaymentStatus.COMPLETED) {
            refundAdvancePayment(
                    booking.getPaymentIntentId(),
                    booking.getAdvanceAmount(),
                    "Booking Cancelled"
            );
        }

        // 6. Return response
        return buildFullResponse(booking);
    }
    private void releaseProduct(Booking booking) {

        Query query = new Query(
                where("_id").is(booking.getVehicleId())
                        .and("currentBookingId").is(booking.getBookingId())
        );

        Update update = new Update()
                .set("isAvailable", true)
                .set("currentBookingId", null)
                .set("bookingExpiryDate", null)
                .set("lastUpdated", LocalDateTime.now());

        mongoTemplate.updateFirst(query, update, ProductStatus.class);
    }

    private BookingResponse buildFullResponse(Booking booking) {

        ProductStatus vehicleStatus = productStatusRepository
                .findById(booking.getVehicleId())
                .orElse(null);

        RefundRecord refundRecord = refundRepository
                .findByBookingId(booking.getBookingId())
                .orElse(null);

        return mapToDetailsResponse(booking, vehicleStatus, refundRecord);
    }

    private BookingResponse mapToDetailsResponse(
            Booking booking,
            ProductStatus vehicleStatus,
            RefundRecord refundRecord
    ) {
        return BookingResponse.builder()
                .bookingId(booking.getBookingId())
                .vehicleId(booking.getVehicleId())
                .vehicleName(booking.getVehicleName())
                .customerEmail(booking.getCustomerEmail())
                .bookingStatus(booking.getBookingStatus())
                .paymentStatus(booking.getPaymentStatus())
                .isVehicleAvailable(
                        vehicleStatus != null && vehicleStatus.getIsAvailable()
                )
                .refundStatus(
                        refundRecord != null ? refundRecord.getRefundStatus() : null
                )
                .build();
    }


    public Page<RefundRecord> getAllRefunds(Pageable pageable) {
        return refundRepository.findAll(pageable);
    }

    public Page<RefundRecord> getRefundsByStatus(
            RefundRecord.RefundStatus status,
            Pageable pageable
    ) {
        return refundRepository.findByRefundStatus(status, pageable);
    }

    public RefundRecord getRefundByBookingId(String bookingId) {
        return refundRepository.findByBookingId(bookingId)
                .orElseThrow(() -> new RuntimeException("Refund not found"));
    }





}
