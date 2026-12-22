package com.zygo.matching;

import com.zygo.matching.repository.CorridorMatchingRepository;
import com.zygo.matching.repository.RideMatchRow;
import com.zygo.matching.service.CorridorMatchingService;
import com.zygo.matching.service.CorridorMatchingService.CorridorSearchRequest;
import com.zygo.matching.service.CorridorMatchingService.RideMatchResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CorridorMatchingServiceTest {

    @Mock
    private CorridorMatchingRepository repository;

    private CorridorMatchingService service;

    @BeforeEach
    void setUp() {
        service = new CorridorMatchingService(repository);
    }

    @Test
    void rejectsNonPositiveSeatsWithoutQueryingRepository() {
        Instant target = Instant.parse("2026-12-23T03:00:00Z");
        CorridorSearchRequest request = new CorridorSearchRequest(
                12.9308, 77.5838,
                12.9716, 77.5946,
                1500.0, 1500.0,
                0,
                target,
                Duration.ofMinutes(15),
                10
        );

        assertThrows(IllegalArgumentException.class, () -> service.findMatches(request));
        verifyNoInteractions(repository);
    }

    @Test
    void clampsLimitAndAppliesDefaultDepartureWindow() {
        Instant target = Instant.parse("2026-12-23T03:00:00Z");
        CorridorSearchRequest request = new CorridorSearchRequest(
                12.9308, 77.5838,
                12.9716, 77.5946,
                1200.0, 1800.0,
                2,
                target,
                null,
                500
        );

        when(repository.searchCorridorRides(
                anyDouble(), anyDouble(), anyDouble(), anyDouble(),
                anyDouble(), anyDouble(), anyInt(),
                any(), any(), any(), anyInt()
        )).thenReturn(List.of());

        List<RideMatchResponse> result = service.findMatches(request);

        assertTrue(result.isEmpty());

        ArgumentCaptor<Instant> windowStartCaptor = ArgumentCaptor.forClass(Instant.class);
        ArgumentCaptor<Instant> windowEndCaptor = ArgumentCaptor.forClass(Instant.class);
        ArgumentCaptor<Integer> limitCaptor = ArgumentCaptor.forClass(Integer.class);

        verify(repository).searchCorridorRides(
                eq(12.9308), eq(77.5838),
                eq(12.9716), eq(77.5946),
                eq(1200.0), eq(1800.0),
                eq(2),
                windowStartCaptor.capture(),
                windowEndCaptor.capture(),
                eq(target),
                limitCaptor.capture()
        );

        assertEquals(target.minus(Duration.ofMinutes(30)), windowStartCaptor.getValue());
        assertEquals(target.plus(Duration.ofMinutes(30)), windowEndCaptor.getValue());
        assertEquals(50, limitCaptor.getValue());
    }

    @Test
    void mapsRideMatchRowFieldsToResponse() {
        UUID rideId = UUID.randomUUID();
        UUID hostId = UUID.randomUUID();
        Instant departureAt = Instant.parse("2026-12-23T03:10:00Z");
        Instant target = Instant.parse("2026-12-23T03:00:00Z");

        RideMatchRow row = new RideMatchRow(
                rideId,
                hostId,
                departureAt,
                3,
                450L,
                320.5,
                610.25
        );

        when(repository.searchCorridorRides(
                anyDouble(), anyDouble(), anyDouble(), anyDouble(),
                anyDouble(), anyDouble(), anyInt(),
                any(), any(), any(), anyInt()
        )).thenReturn(List.of(row));

        CorridorSearchRequest request = new CorridorSearchRequest(
                12.9308, 77.5838,
                12.9716, 77.5946,
                1500.0, 1500.0,
                1,
                target,
                Duration.ofMinutes(20),
                10
        );

        List<RideMatchResponse> responses = service.findMatches(request);

        assertEquals(1, responses.size());
        RideMatchResponse response = responses.getFirst();
        assertEquals(rideId.toString(), response.rideId());
        assertEquals(hostId.toString(), response.hostId());
        assertEquals(departureAt, response.departureAt());
        assertEquals(3, response.availableSeats());
        assertEquals(450L, response.farePerKmPaise());
        assertEquals(320.5, response.pickupDistanceMeters());
        assertEquals(610.25, response.dropDistanceMeters());
    }
}