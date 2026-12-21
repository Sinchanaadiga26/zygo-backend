package com.zygo.matching.web;

import com.zygo.shared.web.ApiResponse;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/rides")
public class MatchingController {
    private final EntityManager em;

    public MatchingController(EntityManager em) {
        this.em = em;
    }

    public record SearchReq(
            double pickupLat, double pickupLng,
            double dropLat, double dropLng,
            double walkRadiusMeters,
            int seats,
            boolean womenOnly
    ) {}

    @PostMapping("/search")
    @SuppressWarnings("unchecked")
    public ApiResponse<List<Map<String, Object>>> search(@RequestBody SearchReq req) {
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
        q.setParameter("seats", Math.max(1, req.seats()));
        q.setParameter("womenOnly", req.womenOnly());

        List<Object[]> rows = q.getResultList();
        List<Map<String, Object>> results = rows.stream().map(r -> Map.<String, Object>of(
                "rideId", UUID.fromString(r[0].toString()),
                "hostId", UUID.fromString(r[1].toString()),
                "departureAt", r[2],
                "distanceKm", r[3],
                "farePerKmPaise", r[4],
                "availableSeats", r[5],
                "pickupProgress", r[6],
                "dropProgress", r[7]
        )).toList();
        return ApiResponse.ok(results);
    }
}
