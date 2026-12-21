package com.zygo.ride.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "bookings")
@Getter
@Setter
public class BookingEntity {
    @Id
    private UUID id;
    private UUID rideId;
    private UUID guestId;
    private double pickupLat;
    private double pickupLng;
    private double dropLat;
    private double dropLng;
    private int seatsBooked;
    private long farePaise;
    private String pickupPin;
    private String status = "CONFIRMED";
    private String idempotencyKey;
    private Instant createdAt = Instant.now();
}
