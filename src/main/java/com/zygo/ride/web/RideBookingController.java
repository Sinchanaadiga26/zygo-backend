package com.zygo.ride.web;

import com.zygo.ride.domain.BookingEntity;
import com.zygo.ride.domain.RideEntity;
import com.zygo.ride.domain.RideTemplateEntity;
import com.zygo.ride.repository.BookingRepository;
import com.zygo.ride.repository.RideRepository;
import com.zygo.ride.service.RideBookingService;
import com.zygo.shared.security.CurrentUser;
import com.zygo.shared.web.ApiResponse;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
public class RideBookingController {
    private final RideBookingService service;
    private final RideRepository rideRepo;
    private final BookingRepository bookingRepo;

    public RideBookingController(RideBookingService service, RideRepository rideRepo, BookingRepository bookingRepo) {
        this.service = service;
        this.rideRepo = rideRepo;
        this.bookingRepo = bookingRepo;
    }

    public record TemplateReq(
            UUID vehicleId, String daysOfWeek, LocalTime departureTime,
            double originLat, double originLng, double destLat, double destLng,
            double distanceKm, String mode, boolean womenOnly, boolean autoAccept
    ) {}

    @PostMapping("/ride-templates")
    public ApiResponse<RideTemplateEntity> createTemplate(@AuthenticationPrincipal CurrentUser u, @RequestBody TemplateReq req) {
        return ApiResponse.ok(service.createTemplate(
                u.userId(), req.vehicleId(), req.daysOfWeek(), req.departureTime(),
                req.originLat(), req.originLng(), req.destLat(), req.destLng(),
                req.distanceKm(), req.mode(), req.womenOnly(), req.autoAccept()
        ));
    }

    public record PublishRideReq(
            UUID vehicleId, String mode, Instant departureAt,
            double originLat, double originLng, double destLat, double destLng,
            double distanceKm, int totalSeats, boolean womenOnly, boolean autoAccept
    ) {}

    @PostMapping("/rides")
    public ApiResponse<RideEntity> publish(@AuthenticationPrincipal CurrentUser u, @RequestBody PublishRideReq req) {
        return ApiResponse.ok(service.publishRide(
                u.userId(), req.vehicleId(), req.mode(), req.departureAt(),
                req.originLat(), req.originLng(), req.destLat(), req.destLng(),
                req.distanceKm(), req.totalSeats(), req.womenOnly(), req.autoAccept()
        ));
    }

    @GetMapping("/rides/my-hosted")
    public ApiResponse<List<RideEntity>> myHosted(@AuthenticationPrincipal CurrentUser u) {
        return ApiResponse.ok(rideRepo.findByHostIdOrderByDepartureAtDesc(u.userId()));
    }

    @PostMapping("/rides/{rideId}/start")
    public ApiResponse<String> start(@AuthenticationPrincipal CurrentUser u, @PathVariable UUID rideId) {
        service.startRide(rideId, u.userId());
        return ApiResponse.ok("IN_PROGRESS");
    }

    @PostMapping("/rides/{rideId}/complete")
    public ApiResponse<String> complete(@AuthenticationPrincipal CurrentUser u, @PathVariable UUID rideId) {
        service.completeRide(rideId, u.userId());
        return ApiResponse.ok("COMPLETED");
    }

    public record BookReq(double pickupLat, double pickupLng, double dropLat, double dropLng, int seats) {}

    @PostMapping("/rides/{rideId}/bookings")
    public ApiResponse<BookingEntity> book(
            @AuthenticationPrincipal CurrentUser u,
            @PathVariable UUID rideId,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @RequestBody BookReq req
    ) {
        return ApiResponse.ok(service.bookSeat(
                rideId, u.userId(), idempotencyKey,
                req.pickupLat(), req.pickupLng(), req.dropLat(), req.dropLng(), req.seats()
        ));
    }

    public record ApproveReq(boolean approve) {}

    @PostMapping("/bookings/{bookingId}/approve")
    public ApiResponse<BookingEntity> approve(@AuthenticationPrincipal CurrentUser u, @PathVariable UUID bookingId, @RequestBody ApproveReq req) {
        return ApiResponse.ok(service.approveBooking(bookingId, u.userId(), req.approve()));
    }

    public record BoardReq(String pin) {}

    @PostMapping("/bookings/{bookingId}/board")
    public ApiResponse<BookingEntity> board(@AuthenticationPrincipal CurrentUser u, @PathVariable UUID bookingId, @RequestBody BoardReq req) {
        return ApiResponse.ok(service.boardGuest(bookingId, u.userId(), req.pin()));
    }

    @PostMapping("/bookings/{bookingId}/cancel")
    public ApiResponse<BookingEntity> cancel(@AuthenticationPrincipal CurrentUser u, @PathVariable UUID bookingId) {
        return ApiResponse.ok(service.cancelBooking(bookingId, u.userId()));
    }

    @GetMapping("/bookings/my")
    public ApiResponse<List<BookingEntity>> myBookings(@AuthenticationPrincipal CurrentUser u) {
        return ApiResponse.ok(bookingRepo.findByGuestIdOrderByCreatedAtDesc(u.userId()));
    }
}
