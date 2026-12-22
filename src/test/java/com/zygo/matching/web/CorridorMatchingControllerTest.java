package com.zygo.matching.web;

import com.zygo.matching.service.CorridorMatchingService;
import com.zygo.matching.service.CorridorMatchingService.CorridorSearchRequest;
import com.zygo.matching.service.CorridorMatchingService.RideMatchResponse;
import com.zygo.shared.security.JwtService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(CorridorMatchingController.class)
@AutoConfigureMockMvc(addFilters = false)
class CorridorMatchingControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CorridorMatchingService matchingService;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private StringRedisTemplate stringRedisTemplate;

    @Test
    void returnsMatchesAndBindsQueryParams() throws Exception {
        Instant target = Instant.parse("2026-12-23T03:00:00Z");
        RideMatchResponse match = new RideMatchResponse(
                UUID.randomUUID().toString(),
                UUID.randomUUID().toString(),
                target,
                2,
                500L,
                240.0,
                410.5
        );
        when(matchingService.findMatches(any())).thenReturn(List.of(match));

        mockMvc.perform(get("/api/v1/matching/corridor")
                        .param("pickupLat", "12.9308")
                        .param("pickupLng", "77.5838")
                        .param("dropLat", "12.9758")
                        .param("dropLng", "77.6080")
                        .param("targetDeparture", "2026-12-23T03:00:00Z")
                        .param("departureWindowMinutes", "45")
                        .param("limit", "15"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].availableSeats").value(2))
                .andExpect(jsonPath("$[0].farePerKmPaise").value(500));

        ArgumentCaptor<CorridorSearchRequest> captor = ArgumentCaptor.forClass(CorridorSearchRequest.class);
        verify(matchingService).findMatches(captor.capture());
        CorridorSearchRequest req = captor.getValue();
        assertEquals(Duration.ofMinutes(45), req.departureWindow());
        assertEquals(15, req.limit());
        assertEquals(target, req.targetDeparture());
    }

    @Test
    void returnsBadRequestWhenTargetDepartureMissing() throws Exception {
        mockMvc.perform(get("/api/v1/matching/corridor")
                        .param("pickupLat", "12.9308")
                        .param("pickupLng", "77.5838")
                        .param("dropLat", "12.9758")
                        .param("dropLng", "77.6080"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(matchingService);
    }

    @Test
    void returnsBadRequestOnMalformedCoordinate() throws Exception {
        mockMvc.perform(get("/api/v1/matching/corridor")
                        .param("pickupLat", "not-a-number")
                        .param("pickupLng", "77.5838")
                        .param("dropLat", "12.9758")
                        .param("dropLng", "77.6080")
                        .param("targetDeparture", "2026-12-23T03:00:00Z"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(matchingService);
    }

    @Test
    void returnsBadRequestWhenLatitudeOutOfRange() throws Exception {
        mockMvc.perform(get("/api/v1/matching/corridor")
                        .param("pickupLat", "120.0")
                        .param("pickupLng", "77.5838")
                        .param("dropLat", "12.9758")
                        .param("dropLng", "77.6080")
                        .param("targetDeparture", "2026-12-23T03:00:00Z"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(matchingService);
    }
}