package com.zygo.ride;

import com.zygo.ride.domain.BookingEntity;
import com.zygo.ride.domain.RideEntity;
import com.zygo.ride.repository.BookingRepository;
import com.zygo.ride.repository.RideRepository;
import com.zygo.ride.repository.RideTemplateRepository;
import com.zygo.ride.service.RideBookingService;
import com.zygo.shared.exception.BusinessException;
import com.zygo.user.api.UserFacade;
import com.zygo.wallet.api.WalletFacade;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.http.HttpStatus;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BookingIdempotencyServiceTest {

    @Mock private RideRepository rideRepo;
    @Mock private BookingRepository bookingRepo;
    @Mock private RideTemplateRepository templateRepo;
    @Mock private WalletFacade walletFacade;
    @Mock private UserFacade userFacade;
    @Mock private StringRedisTemplate redis;
    @Mock private ValueOperations<String, String> valueOps;
    @Mock private ApplicationEventPublisher events;
    @Mock private RideEntity ride;

    private RideBookingService service;
    private UUID rideId;
    private UUID hostId;
    private UUID guestId;

    @BeforeEach
    void setUp() {
        service = new RideBookingService(
                rideRepo, bookingRepo, templateRepo,
                walletFacade, userFacade, redis, events,
                4, 400, 200, 25, 1500
        );

        rideId = UUID.randomUUID();
        hostId = UUID.randomUUID();
        guestId = UUID.randomUUID();

        AtomicInteger availableSeats = new AtomicInteger(3);
        AtomicReference<RideEntity.RideStatus> status = new AtomicReference<>(RideEntity.RideStatus.SCHEDULED);

        lenient().when(ride.getId()).thenReturn(rideId);
        lenient().when(ride.getHostId()).thenReturn(hostId);
        lenient().when(ride.getDepartureAt()).thenReturn(Instant.now().plus(Duration.ofHours(2)));
        lenient().when(ride.getDistanceKm()).thenReturn(10.0);
        lenient().when(ride.getFarePerKmPaise()).thenReturn(Integer.valueOf(400));
        lenient().when(ride.getAvailableSeats()).thenAnswer(inv -> availableSeats.get());
        lenient().doAnswer(inv -> {
            availableSeats.set(inv.getArgument(0));
            return null;
        }).when(ride).setAvailableSeats(anyInt());
        lenient().when(ride.isAutoAccept()).thenReturn(true);
        lenient().when(ride.getStatus()).thenAnswer(inv -> status.get());
        lenient().doAnswer(inv -> {
            status.set(inv.getArgument(0));
            return null;
        }).when(ride).setStatus((RideEntity.RideStatus) any());

        ConcurrentHashMap<String, BookingEntity> byKey = new ConcurrentHashMap<>();
        ConcurrentHashMap<UUID, BookingEntity> byId = new ConcurrentHashMap<>();

        lenient().when(redis.opsForValue()).thenReturn(valueOps);
        lenient().when(valueOps.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(true);
        lenient().when(rideRepo.findById(rideId)).thenReturn(Optional.of(ride));
        lenient().when(bookingRepo.findByIdempotencyKey(anyString()))
                .thenAnswer(inv -> Optional.ofNullable(byKey.get(inv.getArgument(0))));
        lenient().when(bookingRepo.findById(any(UUID.class)))
                .thenAnswer(inv -> Optional.ofNullable(byId.get(inv.getArgument(0))));
        lenient().when(bookingRepo.save(any(BookingEntity.class))).thenAnswer(inv -> {
            BookingEntity b = inv.getArgument(0);
            byId.put(b.getId(), b);
            if (b.getIdempotencyKey() != null) {
                byKey.put(b.getIdempotencyKey(), b);
            }
            return b;
        });
        lenient().when(bookingRepo.findByRideId(rideId))
                .thenAnswer(inv -> List.copyOf(byId.values()));
    }

    @Test
    void missingIdempotencyKeyReturns400() {
        BusinessException ex = assertThrows(BusinessException.class, () ->
                service.bookSeat(rideId, guestId, " ", 12.9, 77.6, 12.85, 77.62, 1)
        );
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
    }

    @Test
    void sameKeyAndPayloadReplaysSameBooking() {
        String key = "idem-1";
        BookingEntity first = service.bookSeat(rideId, guestId, key, 12.9, 77.6, 12.85, 77.62, 1);
        BookingEntity replay = service.bookSeat(rideId, guestId, key, 12.9, 77.6, 12.85, 77.62, 1);

        assertEquals(first.getId(), replay.getId());
        verify(walletFacade, times(1)).holdFare(eq(guestId), eq(4000L), anyString(), anyString());
    }

    @Test
    void sameKeyWithChangedPayloadReturns409() {
        String key = "idem-2";
        service.bookSeat(rideId, guestId, key, 12.9, 77.6, 12.85, 77.62, 1);

        BusinessException ex = assertThrows(BusinessException.class, () ->
                service.bookSeat(rideId, guestId, key, 12.9, 77.6, 12.86, 77.62, 1)
        );
        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
    }

    @Test
    void cancelReleasesAndCompleteSettles() {
        BookingEntity b = service.bookSeat(rideId, guestId, "idem-3", 12.9, 77.6, 12.85, 77.62, 1);
        service.cancelBooking(b.getId(), guestId);
        verify(walletFacade, times(1)).releaseFare(eq(guestId), eq(4000L), anyString(), anyString());

        BookingEntity b2 = service.bookSeat(rideId, guestId, "idem-4", 12.9, 77.6, 12.85, 77.62, 1);
        service.startRide(rideId, hostId);
        service.completeRide(rideId, hostId);
        verify(walletFacade, times(1)).settleRide(eq(guestId), eq(hostId), eq(4000L), eq(0L), anyString(), anyString());
    }
}
