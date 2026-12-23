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
import org.springframework.data.redis.core.script.RedisScript;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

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

    private RideBookingService service;
    private UUID rideId;
    private UUID hostId;
    private UUID guestId;
    private RideEntity ride;

    @BeforeEach
    void setUp() {
        service = new RideBookingService(
                rideRepo,
                bookingRepo,
                templateRepo,
                walletFacade,
                userFacade,
                redis,
                events,
                4,
                400L,
                200L,
                25,
                1500L
        );

        rideId = UUID.randomUUID();
        hostId = UUID.randomUUID();
        guestId = UUID.randomUUID();

        ride = new RideEntity(
                rideId,
                hostId,
                UUID.randomUUID(),
                Instant.now().plus(Duration.ofHours(4)),
                10.0,
                300,
                3,
                3,
                false,
                true,
                RideEntity.RideStatus.SCHEDULED,
                "0102000020E610000002000000",
                Instant.now()
        );

        ConcurrentHashMap<String, BookingEntity> byKey = new ConcurrentHashMap<>();
        ConcurrentHashMap<UUID, BookingEntity> byId = new ConcurrentHashMap<>();
        ConcurrentHashMap<UUID, RideEntity> rides = new ConcurrentHashMap<>();
        rides.put(rideId, ride);

        lenient().when(redis.opsForValue()).thenReturn(valueOps);
        lenient().when(valueOps.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(true);
        lenient().when(redis.execute(any(RedisScript.class), anyList(), any())).thenReturn(1L);

        lenient().when(rideRepo.findById(rideId)).thenAnswer(inv -> Optional.ofNullable(rides.get(rideId)));
        lenient().when(rideRepo.decrementAvailableSeats(eq(rideId), anyInt())).thenAnswer(inv -> {
            int seats = inv.getArgument(1);
            RideEntity current = rides.get(rideId);
            if (current == null || current.getStatus() != RideEntity.RideStatus.SCHEDULED || current.getAvailableSeats() < seats) {
                return 0;
            }
            current.setAvailableSeats(current.getAvailableSeats() - seats);
            return 1;
        });
        lenient().when(rideRepo.incrementAvailableSeats(eq(rideId), anyInt())).thenAnswer(inv -> {
            int seats = inv.getArgument(1);
            RideEntity current = rides.get(rideId);
            if (current != null) {
                current.setAvailableSeats(Math.min(current.getTotalSeats(), current.getAvailableSeats() + seats));
            }
            return 1;
        });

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
        lenient().when(bookingRepo.saveAndFlush(any(BookingEntity.class))).thenAnswer(inv -> {
            BookingEntity b = inv.getArgument(0);
            byId.put(b.getId(), b);
            if (b.getIdempotencyKey() != null) {
                byKey.put(b.getIdempotencyKey(), b);
            }
            return b;
        });
        lenient().when(bookingRepo.findByRideId(rideId))
                .thenAnswer(inv -> byId.values().stream().filter(b -> b.getRideId().equals(rideId)).toList());
    }

    @Test
    void missingIdempotencyKeyReturns400() {
        BusinessException ex = assertThrows(
                BusinessException.class,
                () -> service.bookSeat(rideId, guestId, " ", 12.9, 77.6, 12.85, 77.62, 1)
        );
        assertEquals(400, ex.getStatus().value());
    }

    @Test
    void sameKeyAndPayloadReplaysSameBooking() {
        String key = "idem-1";
        BookingEntity first = service.bookSeat(rideId, guestId, key, 12.9, 77.6, 12.85, 77.62, 1);
        BookingEntity replay = service.bookSeat(rideId, guestId, key, 12.9, 77.6, 12.85, 77.62, 1);

        assertNotNull(first.getId());
        assertSame(first, replay);
        assertEquals(2, ride.getAvailableSeats());
    }

    @Test
    void sameKeyWithChangedPayloadReturns409() {
        String key = "idem-2";
        service.bookSeat(rideId, guestId, key, 12.9, 77.6, 12.85, 77.62, 1);

        BusinessException ex = assertThrows(
                BusinessException.class,
                () -> service.bookSeat(rideId, guestId, key, 12.9, 77.6, 12.85, 77.62, 2)
        );
        assertEquals(409, ex.getStatus().value());
    }

    @Test
    void cancelReleasesAndCompleteSettles() {
        BookingEntity cancelled = service.bookSeat(rideId, guestId, "idem-3", 12.9, 77.6, 12.85, 77.62, 1);
        service.cancelBooking(cancelled.getId(), guestId);
        assertEquals("CANCELLED", cancelled.getStatus());
        assertEquals(3, ride.getAvailableSeats());

        BookingEntity boarded = service.bookSeat(rideId, guestId, "idem-4", 12.9, 77.6, 12.85, 77.62, 1);
        service.startRide(rideId, hostId);
        service.boardGuest(boarded.getId(), hostId, boarded.getPickupPin());
        service.completeRide(rideId, hostId);

        assertEquals("COMPLETED", boarded.getStatus());
        verify(walletFacade).settleRide(
                eq(guestId), eq(hostId), eq(boarded.getFarePaise()), eq(0L),
                eq(rideId.toString()), eq("settle:" + boarded.getId())
        );
    }
}