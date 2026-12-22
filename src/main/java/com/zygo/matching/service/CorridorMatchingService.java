package com.zygo.matching.service;

import com.zygo.matching.repository.CorridorMatchingRepository;
import com.zygo.matching.repository.RideMatchRow;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

@Service
public class CorridorMatchingService {

    private final CorridorMatchingRepository repository;

    public CorridorMatchingService(CorridorMatchingRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public List<RideMatchResponse> findMatches(CorridorSearchRequest req) {
        if (req.seatsNeeded() <= 0) {
            throw new IllegalArgumentException("seatsNeeded must be positive");
        }
        int safeLimit = Math.clamp(req.limit(), 1, 50);
        Duration window = req.departureWindow() != null ? req.departureWindow() : Duration.ofMinutes(30);

        Instant target = req.targetDeparture();
        Instant windowStart = target.minus(window);
        Instant windowEnd = target.plus(window);

        List<RideMatchRow> rows = repository.searchCorridorRides(
                req.pickupLat(),
                req.pickupLng(),
                req.dropLat(),
                req.dropLng(),
                req.maxPickupMeters(),
                req.maxDropMeters(),
                req.seatsNeeded(),
                windowStart,
                windowEnd,
                target,
                safeLimit
        );

        return rows.stream()
                .map(RideMatchResponse::from)
                .toList();
    }

    public record CorridorSearchRequest(
            double pickupLat,
            double pickupLng,
            double dropLat,
            double dropLng,
            double maxPickupMeters,
            double maxDropMeters,
            int seatsNeeded,
            Instant targetDeparture,
            Duration departureWindow,
            int limit
    ) {}

    public record RideMatchResponse(
            String rideId,
            String hostId,
            Instant departureAt,
            int availableSeats,
            long farePerKmPaise,
            double pickupDistanceMeters,
            double dropDistanceMeters
    ) {
        static RideMatchResponse from(RideMatchRow row) {
    return new RideMatchResponse(
            row.rideId().toString(),
            row.hostId().toString(),
            row.departureAt(),
            row.availableSeats(),
            row.farePerKmPaise(),
            row.pickupDistMeters(),
            row.dropDistMeters()
    );
}
    }
}