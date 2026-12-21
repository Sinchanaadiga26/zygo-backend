package com.zygo.ride.api;

import java.util.UUID;

public record BookingCancelledEvent(UUID bookingId, UUID rideId, UUID guestId, UUID hostId, long penaltyPaise) {}
