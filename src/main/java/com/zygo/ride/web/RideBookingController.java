package com.zygo.ride.web;

import com.zygo.ride.domain.BookingEntity;
import com.zygo.ride.domain.RideEntity;
import com.zygo.ride.domain.RideTemplateEntity;
import com.zygo.ride.repository.RideRepository;
import com.zygo.ride.service.RideBookingService;
import com.zygo.shared.exception.ResourceNotFoundException;
import com.zygo.shared.security.CurrentUser;
import com.zygo.shared.web.ApiResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
public class RideBookingController {

    private final RideBookingService rideBookingService;
    private final RideRepository rideRepository;

    public RideBookingController(RideBookingService rideBookingService, RideRepository rideRepository) {
        this.rideBookingService = rideBookingService;
        this.rideRepository = rideRepository;
    }

    public record CreateTemplateReq(
            @NotNull UUID vehicleId,
            @NotBlank String daysOfWeek,
            @NotNull LocalTime departureTime,
            @DecimalMin("-90.0") @DecimalMax("90.0") double originLat,
            @DecimalMin("-180.0") @DecimalMax("180.0") double originLng,
            @DecimalMin("-90.0") @DecimalMax("90.0") double destLat,
            @DecimalMin("-180.0") @DecimalMax("180.0") double destLng,
            double distanceKm,
            @NotBlank String mode,
            boolean womenOnly,
            boolean autoAccept
    ) {}

    public record PublishRideReq(
            @NotNull UUID vehicleId,
            @NotBlank String mode,
            @NotNull Instant departureAt,
            @DecimalMin("-90.0") @DecimalMax("90.0") double originLat,
            @DecimalMin("-180.0") @DecimalMax("180.0") double originLng,
            @DecimalMin("-90.0") @DecimalMax("90.0") double destLat,
            @DecimalMin("-180.0") @DecimalMax("180.0") double destLng,
            double distanceKm,
            @Min(1) int totalSeats,
            boolean womenOnly,
            boolean autoAccept
    ) {}

    public record BookSeatReq(
            @DecimalMin("-90.0") @DecimalMax("90.0") double pickupLat,
            @DecimalMin("-180.0") @DecimalMax("180.0") double pickupLng,
            @DecimalMin("-90.0") @DecimalMax("90.0") double dropLat,
            @DecimalMin("-180.0") @DecimalMax("180.0") double dropLng,
            @Min(1) int seats
    ) {}

    public record ApproveBookingReq(boolean approve) {}

    public record BoardGuestReq(@NotBlank String pin) {}

    @GetMapping("/rides/my-hosted")
    public ApiResponse<List<RideEntity>> myHosted(@AuthenticationPrincipal CurrentUser u) {
        return ApiResponse.ok(rideRepository.findByHostIdOrderByDepartureAtDesc(u.userId()));
    }

    @GetMapping("/rides/{rideId}")
    public ApiResponse<RideEntity> getRide(@PathVariable UUID rideId) {
        RideEntity ride = rideRepository.findById(rideId)
                .orElseThrow(() -> new ResourceNotFoundException("Ride not found"));
        return ApiResponse.ok(ride);
    }

    @PostMapping("/rides/templates")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<RideTemplateEntity> createTemplate(
            @AuthenticationPrincipal CurrentUser u,
            @Valid @RequestBody CreateTemplateReq req
    ) {
        RideTemplateEntity template = rideBookingService.createTemplate(
                u.userId(),
                req.vehicleId(),
                req.daysOfWeek(),
                req.departureTime(),
                req.originLat(),
                req.originLng(),
                req.destLat(),
                req.destLng(),
                req.distanceKm(),
                req.mode(),
                req.womenOnly(),
                req.autoAccept()
        );
        return ApiResponse.ok(template);
    }

    @PostMapping("/rides")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<RideEntity> publishRide(
            @AuthenticationPrincipal CurrentUser u,
            @Valid @RequestBody PublishRideReq req
    ) {
        RideEntity ride = rideBookingService.publishRide(
                u.userId(),
                req.vehicleId(),
                req.mode(),
                req.departureAt(),
                req.originLat(),
                req.originLng(),
                req.destLat(),
                req.destLng(),
                req.distanceKm(),
                req.totalSeats(),
                req.womenOnly(),
                req.autoAccept()
        );
        return ApiResponse.ok(ride);
    }

    @PostMapping("/rides/{rideId}/bookings")
    public ApiResponse<BookingEntity> bookSeat(
            @AuthenticationPrincipal CurrentUser u,
            @PathVariable UUID rideId,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody BookSeatReq req
    ) {
        String effectiveKey = (idempotencyKey == null || idempotencyKey.isBlank())
                ? UUID.randomUUID().toString()
                : idempotencyKey.trim();

        BookingEntity booking = rideBookingService.bookSeat(
                rideId,
                u.userId(),
                effectiveKey,
                req.pickupLat(),
                req.pickupLng(),
                req.dropLat(),
                req.dropLng(),
                req.seats()
        );
        return ApiResponse.ok(booking);
    }

    @PostMapping("/bookings/{bookingId}/approve")
    public ApiResponse<BookingEntity> approveBooking(
            @AuthenticationPrincipal CurrentUser u,
            @PathVariable UUID bookingId,
            @Valid @RequestBody ApproveBookingReq req
    ) {
        return ApiResponse.ok(rideBookingService.approveBooking(bookingId, u.userId(), req.approve()));
    }

    @PostMapping("/bookings/{bookingId}/board")
    public ApiResponse<BookingEntity> boardGuest(
            @AuthenticationPrincipal CurrentUser u,
            @PathVariable UUID bookingId,
            @Valid @RequestBody BoardGuestReq req
    ) {
        return ApiResponse.ok(rideBookingService.boardGuest(bookingId, u.userId(), req.pin()));
    }

    @PostMapping("/bookings/{bookingId}/cancel")
    public ApiResponse<BookingEntity> cancelBooking(
            @AuthenticationPrincipal CurrentUser u,
            @PathVariable UUID bookingId
    ) {
        return ApiResponse.ok(rideBookingService.cancelBooking(bookingId, u.userId()));
    }

    @PostMapping("/rides/{rideId}/start")
    public ApiResponse<Void> startRide(
            @AuthenticationPrincipal CurrentUser u,
            @PathVariable UUID rideId
    ) {
        rideBookingService.startRide(rideId, u.userId());
        return ApiResponse.ok(null);
    }

    @PostMapping("/rides/{rideId}/complete")
    public ApiResponse<Void> completeRide(
            @AuthenticationPrincipal CurrentUser u,
            @PathVariable UUID rideId
    ) {
        rideBookingService.completeRide(rideId, u.userId());
        return ApiResponse.ok(null);
    }
}