package com.zygo.ride.repository;

import com.zygo.ride.domain.BookingEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BookingRepository extends JpaRepository<BookingEntity, UUID> {
    Optional<BookingEntity> findByIdempotencyKey(String idempotencyKey);
    List<BookingEntity> findByGuestIdOrderByCreatedAtDesc(UUID guestId);
    List<BookingEntity> findByRideId(UUID rideId);
}
