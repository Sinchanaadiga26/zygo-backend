package com.zygo.ride.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.ColumnTransformer;

@Entity
@Table(name = "rides")
public class RideEntity {

    public enum RideStatus {
        SCHEDULED,
        IN_PROGRESS,
        COMPLETED,
        CANCELLED
    }

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "host_id", nullable = false)
    private UUID hostId;

    @Column(name = "vehicle_id", nullable = false)
    private UUID vehicleId;

    @Column(name = "departure_at", nullable = false)
    private Instant departureAt;

    @Column(name = "distance_km", nullable = false)
    private double distanceKm;

    @Column(name = "fare_per_km_paise", nullable = false)
    private int farePerKmPaise;

    @Column(name = "total_seats", nullable = false)
    private int totalSeats;

    @Column(name = "available_seats", nullable = false)
    private int availableSeats;

    @Column(name = "women_only", nullable = false)
    private boolean womenOnly;

    @Column(name = "auto_accept", nullable = false)
    private boolean autoAccept;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private RideStatus status;

    @ColumnTransformer(
        read = "encode(ST_AsEWKB(route_line::geometry), 'hex')",
        write = "CAST(decode(?, 'hex') AS geography)"
    )
    @Column(name = "route_line", columnDefinition = "geography(LineString,4326)", nullable = false)
    private String routeLine;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected RideEntity() {
    }

    public RideEntity(
            UUID id,
            UUID hostId,
            UUID vehicleId,
            Instant departureAt,
            double distanceKm,
            int farePerKmPaise,
            int totalSeats,
            int availableSeats,
            boolean womenOnly,
            boolean autoAccept,
            RideStatus status,
            String routeLine,
            Instant createdAt) {
        this.id = id;
        this.hostId = hostId;
        this.vehicleId = vehicleId;
        this.departureAt = departureAt;
        this.distanceKm = distanceKm;
        this.farePerKmPaise = farePerKmPaise;
        this.totalSeats = totalSeats;
        this.availableSeats = availableSeats;
        this.womenOnly = womenOnly;
        this.autoAccept = autoAccept;
        this.status = status;
        this.routeLine = routeLine;
        this.createdAt = createdAt;
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public UUID getHostId() {
        return hostId;
    }

    public void setHostId(UUID hostId) {
        this.hostId = hostId;
    }

    public UUID getVehicleId() {
        return vehicleId;
    }

    public void setVehicleId(UUID vehicleId) {
        this.vehicleId = vehicleId;
    }

    public Instant getDepartureAt() {
        return departureAt;
    }

    public void setDepartureAt(Instant departureAt) {
        this.departureAt = departureAt;
    }

    public double getDistanceKm() {
        return distanceKm;
    }

    public void setDistanceKm(double distanceKm) {
        this.distanceKm = distanceKm;
    }

    public int getFarePerKmPaise() {
        return farePerKmPaise;
    }

    public void setFarePerKmPaise(int farePerKmPaise) {
        this.farePerKmPaise = farePerKmPaise;
    }

    public int getTotalSeats() {
        return totalSeats;
    }

    public void setTotalSeats(int totalSeats) {
        this.totalSeats = totalSeats;
    }

    public int getAvailableSeats() {
        return availableSeats;
    }

    public void setAvailableSeats(int availableSeats) {
        this.availableSeats = availableSeats;
    }

    public boolean isWomenOnly() {
        return womenOnly;
    }

    public void setWomenOnly(boolean womenOnly) {
        this.womenOnly = womenOnly;
    }

    public boolean isAutoAccept() {
        return autoAccept;
    }

    public void setAutoAccept(boolean autoAccept) {
        this.autoAccept = autoAccept;
    }

    public RideStatus getStatus() {
        return status;
    }

    public void setStatus(RideStatus status) {
        this.status = status;
    }

    public void setStatus(String status) {
        this.status = status == null ? null : RideStatus.valueOf(status);
    }

    public String getRouteLine() {
        return routeLine;
    }

    public void setRouteLine(String routeLine) {
        this.routeLine = routeLine;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }
}