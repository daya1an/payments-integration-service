package com.daya.payments.service;

import com.daya.payments.document.Booking;

public interface EmailService {

    void sendBookingConfirmation(Booking booking);

    void sendNotification(Booking booking, Booking.BookingStatus status);

    void sendCancellationEmail(Booking booking);

}
