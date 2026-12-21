package com.zygo.ride.api;

import java.util.UUID;

public record RideCompletedEvent(UUID rideId, UUID hostId) {}
