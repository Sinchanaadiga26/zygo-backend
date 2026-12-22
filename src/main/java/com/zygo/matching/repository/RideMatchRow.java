package com.zygo.matching.repository;

import java.time.Instant;
import java.util.UUID;

public record RideMatchRow(
        UUID rideId,
        UUID hostId,
        Instant departureAt,
        int availableSeats,
        long farePerKmPaise,
        double pickupDistMeters,
        double dropDistMeters
) {}