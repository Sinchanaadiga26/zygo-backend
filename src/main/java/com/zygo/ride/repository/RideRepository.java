package com.zygo.ride.repository;

import com.zygo.ride.domain.RideEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface RideRepository extends JpaRepository<RideEntity, UUID> {
    List<RideEntity> findByHostIdOrderByDepartureAtDesc(UUID hostId);

    long countByHostIdAndCreatedAtBetween(UUID hostId, Instant start, Instant end);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
        UPDATE rides
        SET available_seats = available_seats - :seats
        WHERE id = :rideId
          AND status = 'SCHEDULED'
          AND available_seats >= :seats
        """, nativeQuery = true)
    int decrementAvailableSeats(@Param("rideId") UUID rideId, @Param("seats") int seats);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
        UPDATE rides
        SET available_seats = LEAST(total_seats, available_seats + :seats)
        WHERE id = :rideId
        """, nativeQuery = true)
    int incrementAvailableSeats(@Param("rideId") UUID rideId, @Param("seats") int seats);

    @Modifying
    @Query(value = """
        INSERT INTO rides (id, host_id, vehicle_id, departure_at, distance_km, fare_per_km_paise,
            total_seats, available_seats, women_only, auto_accept, status, route_line, created_at)
        VALUES (:id, :hostId, :vehicleId, :departureAt, :distanceKm, :farePerKmPaise,
            :totalSeats, :availableSeats, :womenOnly, :autoAccept, :status,
            ST_GeogFromText(:wkt), :createdAt)
        """, nativeQuery = true)
    void insertWithGeography(
            @Param("id") UUID id,
            @Param("hostId") UUID hostId,
            @Param("vehicleId") UUID vehicleId,
            @Param("departureAt") Instant departureAt,
            @Param("distanceKm") double distanceKm,
            @Param("farePerKmPaise") long farePerKmPaise,
            @Param("totalSeats") int totalSeats,
            @Param("availableSeats") int availableSeats,
            @Param("womenOnly") boolean womenOnly,
            @Param("autoAccept") boolean autoAccept,
            @Param("status") String status,
            @Param("wkt") String wkt,
            @Param("createdAt") Instant createdAt
    );
}