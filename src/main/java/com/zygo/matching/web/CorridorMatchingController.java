package com.zygo.matching.web;

import com.zygo.matching.service.CorridorMatchingService;
import com.zygo.matching.service.CorridorMatchingService.CorridorSearchRequest;
import com.zygo.matching.service.CorridorMatchingService.RideMatchResponse;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping("/api/v1/matching")
public class CorridorMatchingController {

    private final CorridorMatchingService matchingService;

    public CorridorMatchingController(CorridorMatchingService matchingService) {
        this.matchingService = matchingService;
    }

    @GetMapping("/corridor")
    public List<RideMatchResponse> searchCorridor(
            @RequestParam double pickupLat,
            @RequestParam double pickupLng,
            @RequestParam double dropLat,
            @RequestParam double dropLng,
            @RequestParam(defaultValue = "1500") double maxPickupMeters,
            @RequestParam(defaultValue = "1500") double maxDropMeters,
            @RequestParam(defaultValue = "1") int seatsNeeded,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant targetDeparture,
            @RequestParam(defaultValue = "30") long departureWindowMinutes,
            @RequestParam(defaultValue = "10") int limit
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
        return matchingService.findMatches(request);
    }
}