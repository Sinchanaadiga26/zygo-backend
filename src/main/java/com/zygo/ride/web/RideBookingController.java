package com.zygo.ride.web;

import com.zygo.ride.domain.BookingEntity;
import com.zygo.ride.domain.RideEntity;
import com.zygo.ride.repository.RideRepository;
import com.zygo.ride.service.RideBookingService;
import com.zygo.shared.security.CurrentUser;
import com.zygo.shared.web.ApiResponse;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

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

    public record BookSeatReq(
            double pickupLat,
            double pickupLng,
            double dropLat,
            double dropLng,
            int seats
    ) {}

    public record ApproveBookingReq(boolean approve) {}

    public record BoardGuestReq(String pin) {}

    @GetMapping("/rides/my-hosted")
    public ApiResponse<List<RideEntity>> myHosted(@AuthenticationPrincipal CurrentUser u) {
        return ApiResponse.ok(rideRepository.findByHostIdOrderByDepartureAtDesc(u.userId()));
    }

    @PostMapping("/rides/{rideId}/bookings")
    public ApiResponse<BookingEntity> bookSeat(
            @AuthenticationPrincipal CurrentUser u,
            @PathVariable UUID rideId,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @RequestBody BookSeatReq req
    ) {
        BookingEntity booking = rideBookingService.bookSeat(
                rideId,
                u.userId(),
                idempotencyKey,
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
            @RequestBody ApproveBookingReq req
    ) {
        return ApiResponse.ok(rideBookingService.approveBooking(bookingId, u.userId(), req.approve()));
    }

    @PostMapping("/bookings/{bookingId}/board")
    public ApiResponse<BookingEntity> boardGuest(
            @AuthenticationPrincipal CurrentUser u,
            @PathVariable UUID bookingId,
            @RequestBody BoardGuestReq req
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