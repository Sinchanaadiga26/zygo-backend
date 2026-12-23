package com.zygo.matching.repository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Repository
public class CorridorMatchingRepository {

    @PersistenceContext
    private EntityManager entityManager;

    public List<RideMatchRow> searchCorridorRides(
            double pickupLat,
            double pickupLng,
            double dropLat,
            double dropLng,
            double maxPickupMeters,
            double maxDropMeters,
            int seatsNeeded,
            Instant windowStart,
            Instant windowEnd,
            Instant targetDeparture,
            int limit
    ) {
        String sql = """
                WITH pickup AS (
                    SELECT ST_SetSRID(ST_MakePoint(?1, ?2), 4326)::geography AS pt
                ),
                drop_pt AS (
                    SELECT ST_SetSRID(ST_MakePoint(?3, ?4), 4326)::geography AS pt
                )
                SELECT r.id,
                       r.host_id,
                       r.departure_at,
                       r.available_seats,
                       r.fare_per_km_paise,
                       ST_Distance(r.route_line, p.pt) AS pickup_dist_m,
                       ST_Distance(r.route_line, d.pt) AS drop_dist_m
                FROM rides r
                CROSS JOIN pickup p
                CROSS JOIN drop_pt d
                WHERE r.status = 'SCHEDULED'
                  AND r.available_seats >= ?5
                  AND r.departure_at BETWEEN ?6 AND ?7
                  AND ST_DWithin(r.route_line, p.pt, ?8)
                  AND ST_DWithin(r.route_line, d.pt, ?9)
                ORDER BY (ST_Distance(r.route_line, p.pt) + ST_Distance(r.route_line, d.pt)) ASC,
                         ABS(EXTRACT(EPOCH FROM (r.departure_at - ?10))) ASC
                LIMIT ?11
                """;

        @SuppressWarnings("unchecked")
        List<Object[]> rows = entityManager.createNativeQuery(sql)
                .setParameter(1, pickupLng)
                .setParameter(2, pickupLat)
                .setParameter(3, dropLng)
                .setParameter(4, dropLat)
                .setParameter(5, seatsNeeded)
                .setParameter(6, Timestamp.from(windowStart))
                .setParameter(7, Timestamp.from(windowEnd))
                .setParameter(8, maxPickupMeters)
                .setParameter(9, maxDropMeters)
                .setParameter(10, Timestamp.from(targetDeparture))
                .setParameter(11, limit)
                .getResultList();

        return rows.stream()
                .map(r -> new RideMatchRow(
                        toUuid(r[0]),
                        toUuid(r[1]),
                        toInstant(r[2]),
                        ((Number) r[3]).intValue(),
                        ((Number) r[4]).longValue(),
                        ((Number) r[5]).doubleValue(),
                        ((Number) r[6]).doubleValue()
                ))
                .toList();
    }

    private UUID toUuid(Object value) {
        if (value instanceof UUID uuid) {
            return uuid;
        }
        return UUID.fromString(value.toString());
    }

    private Instant toInstant(Object value) {
        if (value instanceof Instant instant) {
            return instant;
        }
        if (value instanceof Timestamp ts) {
            return ts.toInstant();
        }
        if (value instanceof OffsetDateTime odt) {
            return odt.toInstant();
        }
        return Instant.parse(value.toString());
    }
}