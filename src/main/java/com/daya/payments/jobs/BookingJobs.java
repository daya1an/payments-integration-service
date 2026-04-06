package com.daya.payments.jobs;

import com.daya.payments.document.Booking;
import com.daya.payments.document.ProductStatus;
import com.daya.payments.repository.BookingRepository;
import com.daya.payments.service.StripeService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

import static org.springframework.data.mongodb.core.query.Criteria.where;

@Component
@RequiredArgsConstructor
public class BookingJobs {

    private final BookingRepository bookingRepository;
    private final MongoTemplate mongoTemplate;
    private final StripeService stripeService;

    @Scheduled(cron = "0 0 */2 * * *") // every 2 hours
    public void expireOldPendingBookings() {

        // 1. Define cutoff (48 hours)
        LocalDateTime cutoff = LocalDateTime.now().minusHours(48);

        // 2. Fetch expired bookings
        List<Booking> expiredBookings = bookingRepository
                .findByBookingStatusAndCreatedAtBefore(
                        Booking.BookingStatus.PENDING,
                        cutoff
                );

        if (expiredBookings.isEmpty()) return;

        // 3. Process each booking
        for (Booking booking : expiredBookings) {

            try {
                // 4. Update booking status
                booking.setBookingStatus(Booking.BookingStatus.CANCELLED);
                booking.setCancellationReason("Expired due to timeout");
                booking.setUpdatedAt(LocalDateTime.now());

                bookingRepository.save(booking);

                // 5. Release vehicle (atomic safety)
                releaseVehicle(booking);

                // 6. Optional: trigger refund (rare case)
                if (booking.getPaymentStatus() == Booking.PaymentStatus.COMPLETED) {
//                    stripeService.refundAdvancePayment(booking);
                }

            } catch (Exception ex) {
                // Log and continue (avoid stopping batch)
                System.err.println("Failed to expire booking: " + booking.getBookingId());
            }
        }
    }
    private void releaseVehicle(Booking booking) {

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
}
