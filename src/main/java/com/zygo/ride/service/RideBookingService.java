package com.zygo.ride.service;

import com.zygo.matching.api.GeoMath;
import com.zygo.ride.api.BookingCancelledEvent;
import com.zygo.ride.api.BookingConfirmedEvent;
import com.zygo.ride.api.RideCompletedEvent;
import com.zygo.ride.api.RidePublishedEvent;
import com.zygo.ride.domain.BookingEntity;
import com.zygo.ride.domain.RideEntity;
import com.zygo.ride.domain.RideTemplateEntity;
import com.zygo.ride.repository.BookingRepository;
import com.zygo.ride.repository.RideRepository;
import com.zygo.ride.repository.RideTemplateRepository;
import com.zygo.shared.exception.BusinessException;
import com.zygo.shared.exception.ResourceNotFoundException;
import com.zygo.user.api.UserFacade;
import com.zygo.wallet.api.WalletFacade;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

@Service
public class RideBookingService {
    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    private static final String UNLOCK_LUA = """
            if redis.call('get', KEYS[1]) == ARGV[1] then
                return redis.call('del', KEYS[1])
            else
                return 0
            end
            """;

    private final RideRepository rideRepo;
    private final BookingRepository bookingRepo;
    private final RideTemplateRepository templateRepo;
    private final WalletFacade walletFacade;
    private final UserFacade userFacade;
    private final StringRedisTemplate redis;
    private final ApplicationEventPublisher events;
    private final int maxRidesPerDay;
    private final long carCapPaise;
    private final long bikeCapPaise;
    private final int lateCancelFeePercent;
    private final long lateCancelMinPaise;

    public RideBookingService(
            RideRepository rideRepo,
            BookingRepository bookingRepo,
            RideTemplateRepository templateRepo,
            WalletFacade walletFacade,
            UserFacade userFacade,
            StringRedisTemplate redis,
            ApplicationEventPublisher events,
            @Value("${zygo.fare.max-rides-per-host-per-day:4}") int maxRidesPerDay,
            @Value("${zygo.fare.car-cap-paise-per-km:400}") long carCapPaise,
            @Value("${zygo.fare.bike-cap-paise-per-km:200}") long bikeCapPaise,
            @Value("${zygo.fare.late-cancel-fee-percent:25}") int lateCancelFeePercent,
            @Value("${zygo.fare.late-cancel-min-paise:1500}") long lateCancelMinPaise
    ) {
        this.rideRepo = rideRepo;
        this.bookingRepo = bookingRepo;
        this.templateRepo = templateRepo;
        this.walletFacade = walletFacade;
        this.userFacade = userFacade;
        this.redis = redis;
        this.events = events;
        this.maxRidesPerDay = maxRidesPerDay;
        this.carCapPaise = carCapPaise;
        this.bikeCapPaise = bikeCapPaise;
        this.lateCancelFeePercent = lateCancelFeePercent;
        this.lateCancelMinPaise = lateCancelMinPaise;
    }

    @Transactional
    public RideTemplateEntity createTemplate(
            UUID hostId, UUID vehicleId, String daysOfWeek, LocalTime departureTime,
            double originLat, double originLng, double destLat, double destLng,
            double distanceKm, String mode, boolean womenOnly, boolean autoAccept
    ) {
        double effectiveKm = distanceKm > 0
                ? distanceKm
                : GeoMath.haversineKm(originLat, originLng, destLat, destLng);

        RideTemplateEntity t = new RideTemplateEntity();
        t.setId(UUID.randomUUID());
        t.setHostId(hostId);
        t.setVehicleId(vehicleId);
        t.setDaysOfWeek(daysOfWeek);
        t.setDepartureTime(departureTime);
        t.setOriginLat(originLat);
        t.setOriginLng(originLng);
        t.setDestLat(destLat);
        t.setDestLng(destLng);
        t.setDistanceKm(effectiveKm);
        t.setFarePerKmPaise(capForMode(mode));
        t.setWomenOnly(womenOnly);
        t.setAutoAccept(autoAccept);
        t.setActive(true);
        return templateRepo.save(t);
    }

    @Transactional
    public RideEntity publishRide(
            UUID hostId, UUID vehicleId, String mode, Instant departureAt,
            double originLat, double originLng, double destLat, double destLng,
            double distanceKm, int totalSeats, boolean womenOnly, boolean autoAccept
    ) {
        Instant dayStart = LocalDate.now(IST).atStartOfDay(IST).toInstant();
        Instant dayEnd = dayStart.plus(Duration.ofDays(1));
        if (rideRepo.countByHostIdAndCreatedAtBetween(hostId, dayStart, dayEnd) >= maxRidesPerDay) {
            throw new BusinessException("DAILY_RIDE_LIMIT", "Max " + maxRidesPerDay + " rides per host per day enforced", HttpStatus.TOO_MANY_REQUESTS);
        }

        double effectiveKm = distanceKm > 0
                ? distanceKm
                : GeoMath.haversineKm(originLat, originLng, destLat, destLng);
        long cap = capForMode(mode);
        UUID id = UUID.randomUUID();
        String wkt = String.format(Locale.ROOT, "LINESTRING(%f %f, %f %f)", originLng, originLat, destLng, destLat);

        rideRepo.insertWithGeography(
                id, hostId, vehicleId, departureAt, effectiveKm, cap,
                totalSeats, totalSeats, womenOnly, autoAccept, "SCHEDULED", wkt, Instant.now()
        );
        events.publishEvent(new RidePublishedEvent(id, hostId, effectiveKm));
        return rideRepo.findById(id).orElseThrow();
    }

    @Transactional
    public void startRide(UUID rideId, UUID hostId) {
        RideEntity ride = rideRepo.findById(rideId)
                .orElseThrow(() -> new ResourceNotFoundException("Ride not found"));
        if (!ride.getHostId().equals(hostId)) {
            throw new BusinessException("FORBIDDEN", "Only the host can start this ride", HttpStatus.FORBIDDEN);
        }
        if (ride.getStatus() != RideEntity.RideStatus.SCHEDULED) {
            throw new BusinessException("INVALID_STATE", "Only SCHEDULED rides can be started", HttpStatus.CONFLICT);
        }
        ride.setStatus(RideEntity.RideStatus.IN_PROGRESS);
        rideRepo.save(ride);
    }

    @Transactional
    public BookingEntity bookSeat(
            UUID rideId, UUID guestId, String idempotencyKey,
            double pickupLat, double pickupLng, double dropLat, double dropLng, int seats
    ) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new BusinessException("MISSING_HEADER", "Idempotency-Key header is required", HttpStatus.BAD_REQUEST);
        }
        if (seats <= 0) {
            throw new BusinessException("INVALID_SEATS", "Seats must be greater than 0", HttpStatus.BAD_REQUEST);
        }

        String requestHash = payloadHash(rideId, guestId, pickupLat, pickupLng, dropLat, dropLng, seats);

        Optional<BookingEntity> existing = bookingRepo.findByIdempotencyKey(idempotencyKey);
        if (existing.isPresent()) {
            return resolveExistingBooking(existing.get(), guestId, requestHash);
        }

        String lockKey = "lock:ride:" + rideId;
        String lockToken = UUID.randomUUID().toString();
        Boolean acquired = redis.opsForValue().setIfAbsent(lockKey, lockToken, Duration.ofSeconds(10));
        if (Boolean.FALSE.equals(acquired)) {
            throw new BusinessException("RIDE_LOCKED", "Concurrent booking in progress", HttpStatus.CONFLICT);
        }
        boolean decremented = false;
        try {
            RideEntity ride = rideRepo.findById(rideId)
                    .orElseThrow(() -> new ResourceNotFoundException("Ride not found"));
            if (ride.getHostId().equals(guestId)) {
                throw new BusinessException(
                        "SELF_BOOKING_NOT_ALLOWED",
                        "Host cannot book their own ride",
                        HttpStatus.BAD_REQUEST
                );
            }
            if (ride.getStatus() != RideEntity.RideStatus.SCHEDULED) {
                throw new BusinessException("INVALID_STATE", "Ride is not open for booking", HttpStatus.CONFLICT);
            }

            int updated = rideRepo.decrementAvailableSeats(rideId, seats);
            if (updated == 0) {
                throw new BusinessException("SEATS_FULL", "No seats left on this ride", HttpStatus.CONFLICT);
            }
            decremented = true;

            long farePaise = Math.round(ride.getDistanceKm() * ride.getFarePerKmPaise() * seats);

            BookingEntity booking = new BookingEntity();
            booking.setId(UUID.randomUUID());
            booking.setRideId(rideId);
            booking.setGuestId(guestId);
            booking.setPickupLat(pickupLat);
            booking.setPickupLng(pickupLng);
            booking.setDropLat(dropLat);
            booking.setDropLng(dropLng);
            booking.setSeatsBooked(seats);
            booking.setFarePaise(farePaise);
            booking.setPickupPin(String.format("%04d", ThreadLocalRandom.current().nextInt(1000, 9999)));
            booking.setStatus(ride.isAutoAccept() ? "CONFIRMED" : "PENDING");
            booking.setIdempotencyKey(idempotencyKey);
            booking.setPayloadHash(requestHash);

            walletFacade.holdFare(guestId, farePaise, booking.getId().toString(), "hold:" + idempotencyKey);

            BookingEntity saved;
            try {
                saved = bookingRepo.saveAndFlush(booking);
            } catch (DataIntegrityViolationException ex) {
                rideRepo.incrementAvailableSeats(rideId, seats);
                decremented = false;
                BookingEntity raced = bookingRepo.findByIdempotencyKey(idempotencyKey)
                        .orElseThrow(() -> ex);
                return resolveExistingBooking(raced, guestId, requestHash);
            }

            events.publishEvent(new BookingConfirmedEvent(saved.getId(), rideId, guestId, ride.getHostId(), farePaise));
            return saved;
        } catch (RuntimeException ex) {
            if (decremented) {
                rideRepo.incrementAvailableSeats(rideId, seats);
            }
            throw ex;
        } finally {
            redis.execute(
                    new DefaultRedisScript<>(UNLOCK_LUA, Long.class),
                    List.of(lockKey),
                    lockToken
            );
        }
    }

    @Transactional
    public BookingEntity approveBooking(UUID bookingId, UUID hostId, boolean approve) {
        BookingEntity b = bookingRepo.findById(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found"));
        RideEntity r = rideRepo.findById(b.getRideId())
                .orElseThrow(() -> new ResourceNotFoundException("Ride not found"));
        if (!r.getHostId().equals(hostId)) {
            throw new BusinessException("FORBIDDEN", "Only the host can approve/reject bookings", HttpStatus.FORBIDDEN);
        }
        if (!"PENDING".equals(b.getStatus())) {
            throw new BusinessException("INVALID_STATE", "Only PENDING bookings can be approved or rejected", HttpStatus.CONFLICT);
        }
        if (approve) {
            b.setStatus("CONFIRMED");
        } else {
            b.setStatus("CANCELLED");
            rideRepo.incrementAvailableSeats(r.getId(), b.getSeatsBooked());
            walletFacade.releaseFare(b.getGuestId(), b.getFarePaise(), b.getId().toString(), "release:reject:" + b.getId());
        }
        return bookingRepo.save(b);
    }

    @Transactional
    public BookingEntity boardGuest(UUID bookingId, UUID hostId, String pin) {
        BookingEntity b = bookingRepo.findById(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found"));
        RideEntity r = rideRepo.findById(b.getRideId())
                .orElseThrow(() -> new ResourceNotFoundException("Ride not found"));
        if (!r.getHostId().equals(hostId)) {
            throw new BusinessException("FORBIDDEN", "Only the host can verify boarding", HttpStatus.FORBIDDEN);
        }
        if (!"CONFIRMED".equals(b.getStatus())) {
            throw new BusinessException("INVALID_STATE", "Only CONFIRMED bookings can board", HttpStatus.CONFLICT);
        }
        if (pin == null || !b.getPickupPin().equals(pin.trim())) {
            throw new BusinessException("INVALID_PIN", "4-digit Pickup PIN mismatch", HttpStatus.BAD_REQUEST);
        }
        b.setStatus("BOARDED");
        return bookingRepo.save(b);
    }

    @Transactional
    public BookingEntity cancelBooking(UUID bookingId, UUID guestId) {
        BookingEntity b = bookingRepo.findById(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found"));
        if (!b.getGuestId().equals(guestId)) {
            throw new BusinessException("FORBIDDEN", "Only the guest can cancel this booking", HttpStatus.FORBIDDEN);
        }
        if ("CANCELLED".equals(b.getStatus()) || "COMPLETED".equals(b.getStatus())) {
            throw new BusinessException("INVALID_STATE", "Booking cannot be cancelled in status " + b.getStatus(), HttpStatus.CONFLICT);
        }
        RideEntity r = rideRepo.findById(b.getRideId())
                .orElseThrow(() -> new ResourceNotFoundException("Ride not found"));
        long minutesUntilDeparture = Duration.between(Instant.now(), r.getDepartureAt()).toMinutes();
        long penaltyPaise = 0;
        if (minutesUntilDeparture < 30) {
            penaltyPaise = Math.max(lateCancelMinPaise, Math.round(b.getFarePaise() * lateCancelFeePercent / 100.0));
            walletFacade.applyPenalty(guestId, r.getHostId(), penaltyPaise, b.getId().toString(), "cancel:" + b.getId());
            userFacade.adjustTrustScore(guestId, -2);
        } else {
            walletFacade.releaseFare(guestId, b.getFarePaise(), b.getId().toString(), "release:cancel:" + b.getId());
        }
        b.setStatus("CANCELLED");
        rideRepo.incrementAvailableSeats(r.getId(), b.getSeatsBooked());
        BookingEntity saved = bookingRepo.save(b);
        events.publishEvent(new BookingCancelledEvent(b.getId(), r.getId(), guestId, r.getHostId(), penaltyPaise));
        return saved;
    }

    @Transactional
    public void completeRide(UUID rideId, UUID hostId) {
        RideEntity ride = rideRepo.findById(rideId)
                .orElseThrow(() -> new ResourceNotFoundException("Ride not found"));
        if (!ride.getHostId().equals(hostId)) {
            throw new BusinessException("FORBIDDEN", "Only the host can complete this ride", HttpStatus.FORBIDDEN);
        }
        if (ride.getStatus() != RideEntity.RideStatus.IN_PROGRESS) {
            throw new BusinessException("INVALID_STATE", "Only IN_PROGRESS rides can be completed", HttpStatus.CONFLICT);
        }
        ride.setStatus(RideEntity.RideStatus.COMPLETED);
        rideRepo.save(ride);

        for (BookingEntity b : bookingRepo.findByRideId(rideId)) {
            if ("BOARDED".equals(b.getStatus())) {
                b.setStatus("COMPLETED");
                bookingRepo.save(b);
                walletFacade.settleRide(
                        b.getGuestId(), ride.getHostId(), b.getFarePaise(), 0,
                        rideId.toString(), "settle:" + b.getId()
                );
            } else if ("CONFIRMED".equals(b.getStatus())) {
                b.setStatus("NO_SHOW");
                bookingRepo.save(b);
                walletFacade.releaseFare(
                        b.getGuestId(), b.getFarePaise(), b.getId().toString(), "release:noshow:" + b.getId()
                );
            }
        }
        events.publishEvent(new RideCompletedEvent(rideId, ride.getHostId()));
    }

    private BookingEntity resolveExistingBooking(BookingEntity saved, UUID guestId, String requestHash) {
        if (!saved.getGuestId().equals(guestId)
                || (saved.getPayloadHash() != null && !saved.getPayloadHash().equals(requestHash))) {
            throw new BusinessException(
                    "IDEMPOTENCY_CONFLICT",
                    "Idempotency-Key already used with a different request payload",
                    HttpStatus.CONFLICT
            );
        }
        return saved;
    }

    private String payloadHash(
            UUID rideId, UUID guestId,
            double pickupLat, double pickupLng, double dropLat, double dropLng, int seats
    ) {
        String canonical = String.format(
                Locale.ROOT,
                "%s|%s|%.6f|%.6f|%.6f|%.6f|%d",
                rideId, guestId, pickupLat, pickupLng, dropLat, dropLng, seats
        );
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(canonical.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    private long capForMode(String mode) {
        return "BIKE".equalsIgnoreCase(mode) ? bikeCapPaise : carCapPaise;
    }
}