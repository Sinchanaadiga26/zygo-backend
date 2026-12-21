package com.zygo.safety.web;

import com.zygo.safety.api.SosTriggeredEvent;
import com.zygo.shared.security.CurrentUser;
import com.zygo.shared.web.ApiResponse;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
public class SafetyController {
    private final JdbcTemplate jdbc;
    private final ApplicationEventPublisher events;

    public SafetyController(JdbcTemplate jdbc, ApplicationEventPublisher events) {
        this.jdbc = jdbc;
        this.events = events;
    }

    public record SosReq(UUID rideId, double lat, double lng, String notes) {}

    @PostMapping("/safety/sos")
    public ApiResponse<Map<String, Object>> sos(@AuthenticationPrincipal CurrentUser u, @RequestBody SosReq req) {
        UUID id = UUID.randomUUID();
        jdbc.update(
                "INSERT INTO sos_incidents (id, user_id, ride_id, lat, lng, notes, status) VALUES (?, ?, ?, ?, ?, ?, 'OPEN')",
                id, u.userId(), req.rideId(), req.lat(), req.lng(), req.notes()
        );
        events.publishEvent(new SosTriggeredEvent(id, u.userId(), req.rideId(), req.lat(), req.lng()));
        return ApiResponse.ok(Map.of("incidentId", id, "status", "OPEN"));
    }

    public record RatingReq(UUID revieweeId, int stars, String comment) {}

    @PostMapping("/rides/{rideId}/rate")
    public ApiResponse<String> rate(@AuthenticationPrincipal CurrentUser u, @PathVariable UUID rideId, @RequestBody RatingReq req) {
        jdbc.update(
                "INSERT INTO ride_ratings (id, ride_id, reviewer_id, reviewee_id, stars, comment) VALUES (?, ?, ?, ?, ?, ?) ON CONFLICT DO NOTHING",
                UUID.randomUUID(), rideId, u.userId(), req.revieweeId(), req.stars(), req.comment()
        );
        return ApiResponse.ok("RATED");
    }
}
