package com.zygo.user.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "users")
@Getter
@Setter
public class UserEntity {
    @Id
    private UUID id;
    @Column(nullable = false, unique = true)
    private String phone;
    private String fullName;
    private String gender;
    private String emergencyContactPhone;
    private String corpEmail;
    private boolean corpVerified;
    private String kycStatus = "PENDING";
    private int trustScore = 100;
    private double ratingAvg = 5.0;
    private int ratingCount = 0;
    private Instant createdAt = Instant.now();
    private Instant updatedAt = Instant.now();
}
