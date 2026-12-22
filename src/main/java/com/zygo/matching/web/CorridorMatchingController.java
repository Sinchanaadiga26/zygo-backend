package com.zygo.matching.web;

import com.zygo.matching.service.CorridorMatchingService;
import com.zygo.matching.service.CorridorMatchingService.CorridorSearchRequest;
import com.zygo.matching.service.CorridorMatchingService.RideMatchResponse;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

@Validated
@RestController
@RequestMapping("/api/v1/matching")
public class CorridorMatchingController {

    private final CorridorMatchingService matchingService;

    public CorridorMatchingController(CorridorMatchingService matchingService) {
        this.matchingService = matchingService;
    }

    @GetMapping("/corridor")
    public ResponseEntity<List<RideMatchResponse>> searchCorridor(
            @RequestParam
            @DecimalMin(value = "-90.0", message = "pickupLat must be >= -90")
            @DecimalMax(value = "90.0", message = "pickupLat must be <= 90")
            double pickupLat,

            @RequestParam
            @DecimalMin(value = "-180.0", message = "pickupLng must be >= -180")
            @DecimalMax(value = "180.0", message = "pickupLng must be <= 180")
            double pickupLng,

            @RequestParam
            @DecimalMin(value = "-90.0", message = "dropLat must be >= -90")
            @DecimalMax(value = "90.0", message = "dropLat must be <= 90")
            double dropLat,

            @RequestParam
            @DecimalMin(value = "-180.0", message = "dropLng must be >= -180")
            @DecimalMax(value = "180.0", message = "dropLng must be <= 180")
            double dropLng,

            @RequestParam(defaultValue = "1500")
            @Positive(message = "maxPickupMeters must be positive")
            double maxPickupMeters,

            @RequestParam(defaultValue = "1500")
            @Positive(message = "maxDropMeters must be positive")
            double maxDropMeters,

            @RequestParam(defaultValue = "1")
            @Min(value = 1, message = "seatsNeeded must be at least 1")
            int seatsNeeded,

            @RequestParam
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
            Instant targetDeparture,

            @RequestParam(defaultValue = "30")
            @Min(value = 0, message = "departureWindowMinutes must be >= 0")
            @Max(value = 1440, message = "departureWindowMinutes must be <= 1440")
            long departureWindowMinutes,

            @RequestParam(defaultValue = "10")
            @Min(value = 1, message = "limit must be at least 1")
            @Max(value = 50, message = "limit must be at most 50")
            int limit
    ) {
        CorridorSearchRequest request = new CorridorSearchRequest(
                pickupLat,
                pickupLng,
                dropLat,
                dropLng,
                maxPickupMeters,
                maxDropMeters,
                seatsNeeded,
                targetDeparture,
                Duration.ofMinutes(departureWindowMinutes),
                limit
        );

        List<RideMatchResponse> matches = matchingService.findMatches(request);
        return ResponseEntity.ok(matches);
    }
}