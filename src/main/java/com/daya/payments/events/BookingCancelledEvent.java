package com.daya.payments.events;

import com.daya.payments.document.Booking;

public class BookingCancelledEvent {
    private final Booking booking;

    public BookingCancelledEvent(Booking booking) {
        this.booking = booking;
    }

    public Booking getBooking() {
        return booking;
    }
}
