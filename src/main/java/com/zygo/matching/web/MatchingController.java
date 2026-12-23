package com.zygo.matching.web;

import com.zygo.shared.web.ApiResponse;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/rides")
public class MatchingController {

    private final EntityManager em;

    public MatchingController(EntityManager em) {
        this.em = em;
    }

    public record SearchReq(
            @DecimalMin("-90.0") @DecimalMax("90.0") double pickupLat,
            @DecimalMin("-180.0") @DecimalMax("180.0") double pickupLng,
            @DecimalMin("-90.0") @DecimalMax("90.0") double dropLat,
            @DecimalMin("-180.0") @DecimalMax("180.0") double dropLng,
            @DecimalMin("0.0") @DecimalMax("50000.0") double walkRadiusMeters,
            @Min(1) @Max(10) int seats,
            boolean womenOnly
    ) {}

    public record RideSearchResult(
            UUID rideId,
            UUID hostId,
            Object departureAt,
            Object distanceKm,
            Object farePerKmPaise,
            Object availableSeats,
            Object pickupProgress,
            Object dropProgress
    ) {}

    @PostMapping("/search")
    @SuppressWarnings("unchecked")
    public ApiResponse<List<RideSearchResult>> search(@Valid @RequestBody SearchReq req) {
        if (req.pickupLat() == 0.0 && req.pickupLng() == 0.0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid pickup coordinates");
        }

        String sql = """
            SELECT r.id, r.host_id, r.departure_at, r.distance_km, r.fare_per_km_paise, r.available_seats,
                   ST_LineLocatePoint(r.route_line::geometry, ST_SetSRID(ST_MakePoint(:pLng, :pLat), 4326)) AS pickup_pos,
                   ST_LineLocatePoint(r.route_line::geometry, ST_SetSRID(ST_MakePoint(:dLng, :dLat), 4326)) AS drop_pos
            FROM rides r
            WHERE r.status = 'SCHEDULED'
              AND r.available_seats >= :seats
              AND (:womenOnly = FALSE OR r.women_only = TRUE)
              AND ST_DWithin(r.route_line, ST_SetSRID(ST_MakePoint(:pLng, :pLat), 4326)::geography, :radius)
              AND ST_DWithin(r.route_line, ST_SetSRID(ST_MakePoint(:dLng, :dLat), 4326)::geography, :radius)
              AND ST_LineLocatePoint(r.route_line::geometry, ST_SetSRID(ST_MakePoint(:pLng, :pLat), 4326))
                < ST_LineLocatePoint(r.route_line::geometry, ST_SetSRID(ST_MakePoint(:dLng, :dLat), 4326))
            ORDER BY r.departure_at ASC
            LIMIT 25
            """;

        Query q = em.createNativeQuery(sql);
        q.setParameter("pLng", req.pickupLng());
        q.setParameter("pLat", req.pickupLat());
        q.setParameter("dLng", req.dropLng());
        q.setParameter("dLat", req.dropLat());
        q.setParameter("radius", req.walkRadiusMeters() > 0 ? req.walkRadiusMeters() : 1000.0);
        q.setParameter("seats", req.seats());
        q.setParameter("womenOnly", req.womenOnly());

        List<Object[]> rows = q.getResultList();
        List<RideSearchResult> results = rows.stream()
                .map(r -> new RideSearchResult(
                        r[0] == null ? null : UUID.fromString(r[0].toString()),
                        r[1] == null ? null : UUID.fromString(r[1].toString()),
                        r[2],
                        r[3],
                        r[4],
                        r[5],
                        r[6],
                        r[7]
                ))
                .toList();

        return ApiResponse.ok(results);
    }
}