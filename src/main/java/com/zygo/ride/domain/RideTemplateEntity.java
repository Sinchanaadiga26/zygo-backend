package com.zygo.ride.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.time.LocalTime;
import java.util.UUID;

@Entity
@Table(name = "ride_templates")
@Getter
@Setter
public class RideTemplateEntity {
    @Id
    private UUID id;
    private UUID hostId;
    private UUID vehicleId;
    private String daysOfWeek;
    private LocalTime departureTime;
    private double originLat;
    private double originLng;
    private double destLat;
    private double destLng;
    private double distanceKm;
    private long farePerKmPaise;
    private boolean womenOnly;
    private boolean autoAccept = true;
    private boolean active = true;
    private Instant createdAt = Instant.now();
}
