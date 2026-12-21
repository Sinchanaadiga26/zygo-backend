package com.zygo.user.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "vehicles")
@Getter
@Setter
public class VehicleEntity {
    @Id
    private UUID id;
    private UUID userId;
    private String vehicleType; // CAR, BIKE
    private String plateNumber;
    private String model;
    private String color;
    private int seatCapacity;
    private boolean rcVerified;
    private Instant createdAt = Instant.now();
}
