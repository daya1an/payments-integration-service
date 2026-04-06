package com.daya.payments.service.impl;

import com.daya.payments.document.Booking;
import com.daya.payments.service.EmailService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class EmailServiceImpl implements EmailService {

    public void sendBookingConfirmation(Booking booking){
        return;
    }

    public void sendCancellationEmail(Booking booking){
        return;
    }

    public void sendNotification(Booking booking, Booking.BookingStatus status){
        if (status == Booking.BookingStatus.CONFIRMED) {
            sendBookingConfirmation(booking);
        } else if (status == Booking.BookingStatus.CANCELLED) {
            sendCancellationEmail(booking);
        }
    }
}
