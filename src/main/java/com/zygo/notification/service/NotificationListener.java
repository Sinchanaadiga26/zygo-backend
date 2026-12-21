package com.zygo.notification.service;

import com.zygo.ride.api.BookingCancelledEvent;
import com.zygo.ride.api.BookingConfirmedEvent;
import com.zygo.ride.api.RideCompletedEvent;
import com.zygo.ride.api.RidePublishedEvent;
import com.zygo.safety.api.SosTriggeredEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

@Component
public class NotificationListener {
    private static final Logger log = LoggerFactory.getLogger(NotificationListener.class);

    @ApplicationModuleListener
    public void onRidePublished(RidePublishedEvent event) {
        log.info("[FCM/NOTIFY] Ride published: rideId={}, hostId={}, km={}", event.rideId(), event.hostId(), event.distanceKm());
    }

    @ApplicationModuleListener
    public void onBookingConfirmed(BookingConfirmedEvent event) {
        log.info("[FCM/NOTIFY] Booking confirmed: bookingId={}, guestId={}, farePaise={}", event.bookingId(), event.guestId(), event.farePaise());
    }

    @ApplicationModuleListener
    public void onBookingCancelled(BookingCancelledEvent event) {
        log.info("[FCM/NOTIFY] Booking cancelled: bookingId={}, penaltyPaise={}", event.bookingId(), event.penaltyPaise());
    }

    @ApplicationModuleListener
    public void onRideCompleted(RideCompletedEvent event) {
        log.info("[FCM/NOTIFY] Ride completed & settled: rideId={}", event.rideId());
    }

    @ApplicationModuleListener
    public void onSosTriggered(SosTriggeredEvent event) {
        log.error("[SOS-ALERT] Incident {} for user {} on ride {} at ({}, {})",
                event.incidentId(), event.userId(), event.rideId(), event.lat(), event.lng());
    }
}
