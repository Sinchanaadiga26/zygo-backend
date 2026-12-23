package com.zygo.matching.web;

import com.zygo.matching.service.CorridorMatchingService;
import com.zygo.shared.security.JwtService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(CorridorMatchingController.class)
@AutoConfigureMockMvc(addFilters = false)
class CorridorMatchingCorridorEdgeCasesTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CorridorMatchingService matchingService;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private StringRedisTemplate stringRedisTemplate;

    @Test
    void rejectsNonPositivePickupRadius() throws Exception {
        mockMvc.perform(get("/api/v1/matching/corridor")
                        .param("pickupLat", "12.9308")
                        .param("pickupLng", "77.5838")
                        .param("dropLat", "12.9758")
                        .param("dropLng", "77.6080")
                        .param("targetDeparture", "2026-12-23T03:00:00Z")
                        .param("maxPickupMeters", "0"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(matchingService);
    }

    @Test
    void rejectsSeatsBelowMinimum() throws Exception {
        mockMvc.perform(get("/api/v1/matching/corridor")
                        .param("pickupLat", "12.9308")
                        .param("pickupLng", "77.5838")
                        .param("dropLat", "12.9758")
                        .param("dropLng", "77.6080")
                        .param("targetDeparture", "2026-12-23T03:00:00Z")
                        .param("seatsNeeded", "0"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(matchingService);
    }

    @Test
    void rejectsLimitAboveMaximum() throws Exception {
        mockMvc.perform(get("/api/v1/matching/corridor")
                        .param("pickupLat", "12.9308")
                        .param("pickupLng", "77.5838")
                        .param("dropLat", "12.9758")
                        .param("dropLng", "77.6080")
                        .param("targetDeparture", "2026-12-23T03:00:00Z")
                        .param("limit", "51"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(matchingService);
    }

    @Test
    void rejectsDepartureWindowAboveMaximum() throws Exception {
        mockMvc.perform(get("/api/v1/matching/corridor")
                        .param("pickupLat", "12.9308")
                        .param("pickupLng", "77.5838")
                        .param("dropLat", "12.9758")
                        .param("dropLng", "77.6080")
                        .param("targetDeparture", "2026-12-23T03:00:00Z")
                        .param("departureWindowMinutes", "1441"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(matchingService);
    }
}