package com.zygo.ride.api;

import java.util.UUID;

public record RidePublishedEvent(UUID rideId, UUID hostId, double distanceKm) {}
