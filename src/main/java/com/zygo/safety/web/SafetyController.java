package com.zygo.safety.web;

import com.zygo.safety.service.SafetyService;
import com.zygo.shared.security.CurrentUser;
import com.zygo.shared.web.ApiResponse;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
public class SafetyController {

    private final JdbcTemplate jdbc;
    private final SafetyService safetyService;

    public SafetyController(JdbcTemplate jdbc, SafetyService safetyService) {
        this.jdbc = jdbc;
        this.safetyService = safetyService;
    }

    public record SosReq(UUID rideId, double lat, double lng, String notes) {}

    @PostMapping("/safety/sos")
    public ApiResponse<Map<String, Object>> sos(
            @AuthenticationPrincipal CurrentUser u,
            @RequestBody SosReq req
    ) {
        UUID id = safetyService.triggerSos(u.userId(), req);
        return ApiResponse.ok(Map.of("incidentId", id, "status", "OPEN"));
    }

    public record RatingReq(UUID revieweeId, int stars, String comment) {}

    @PostMapping("/rides/{rideId}/rate")
    public ApiResponse<String> rate(
            @AuthenticationPrincipal CurrentUser u,
            @PathVariable UUID rideId,
            @RequestBody RatingReq req
    ) {
        jdbc.update(
                "INSERT INTO ride_ratings (id, ride_id, reviewer_id, reviewee_id, stars, comment) VALUES (?, ?, ?, ?, ?, ?) ON CONFLICT DO NOTHING",
                UUID.randomUUID(), rideId, u.userId(), req.revieweeId(), req.stars(), req.comment()
        );
        return ApiResponse.ok("RATED");
    }
}
