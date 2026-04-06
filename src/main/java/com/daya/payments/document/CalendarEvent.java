package com.daya.payments.document;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDateTime;

@Data
@AllArgsConstructor
@NoArgsConstructor
@Document(collection = "calendar_events")
public class CalendarEvent {

    @Id
    private String eventId; // Google Calendar event ID

    private String bookingId;
    private String customerEmail;
    private String vehicleName;

    private LocalDateTime eventDateTime;

    private String location;
    private String description;

    private LocalDateTime createdAt;

    private Boolean synced;

}