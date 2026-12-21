package com.zygo.ride.api;

import java.util.UUID;

public record BookingConfirmedEvent(UUID bookingId, UUID rideId, UUID guestId, UUID hostId, long farePaise) {}
