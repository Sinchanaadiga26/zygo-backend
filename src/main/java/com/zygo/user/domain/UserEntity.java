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
    /*
     * The UUID is the canonical application identity. The JWT subject stores
     * this UUID, and refresh-token rows, bookings and wallet accounts refer to
     * the same value.
     *
     * Phone is unique because OTP login identifies one account by phone.
     * Other profile fields do not determine authentication identity.
     */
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
