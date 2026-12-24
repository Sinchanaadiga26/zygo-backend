package com.zygo.payout.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.zygo.payout.Payout;
import com.zygo.payout.PayoutRepository;
import com.zygo.payout.PayoutService;
import com.zygo.payout.PayoutStatus;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

@ExtendWith(MockitoExtension.class)
class PayoutWebhookControllerTest {

    private static final String SECRET = "test-webhook-secret";

    @Mock private PayoutRepository payoutRepository;
    @Mock private PayoutService payoutService;

    private MockMvc mockMvc;
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
        PayoutWebhookController controller = new PayoutWebhookController(
            payoutRepository,
            payoutService,
            objectMapper,
            SECRET
        );
        mockMvc = MockMvcBuilders.standaloneSetup(controller).build();
    }

    @Test
    void rejectsMissingSignature() throws Exception {
        String body = """
            {"payoutId":"%s","providerReference":"ref-1","eventStatus":"SETTLED"}
            """.formatted(UUID.randomUUID());

        mockMvc.perform(post("/api/payouts/webhooks")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsTamperedSignature() throws Exception {
        String body = """
            {"payoutId":"%s","providerReference":"ref-1","eventStatus":"SETTLED"}
            """.formatted(UUID.randomUUID());

        mockMvc.perform(post("/api/payouts/webhooks")
                .header("X-Payout-Signature", "deadbeef")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void settlesInitiatedPayoutOnValidSignature() throws Exception {
        UUID payoutId = UUID.randomUUID();
        Payout payout = mock(Payout.class);
        when(payout.getId()).thenReturn(payoutId);
        when(payout.getStatus()).thenReturn(PayoutStatus.INITIATED);
        when(payoutRepository.findById(payoutId)).thenReturn(Optional.of(payout));

        String body = """
            {"payoutId":"%s","providerReference":"ref-123","eventStatus":"SETTLED"}
            """.formatted(payoutId);

        mockMvc.perform(post("/api/payouts/webhooks")
                .header("X-Payout-Signature", hmacHex(body, SECRET))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
            .andExpect(status().isOk());

        verify(payoutService).markProcessing(payoutId);
        verify(payoutService).markSettled(payoutId, "ref-123");
    }

    @Test
    void ignoresDuplicateSettledReplay() throws Exception {
        UUID payoutId = UUID.randomUUID();
        Payout payout = mock(Payout.class);
        when(payout.getStatus()).thenReturn(PayoutStatus.SETTLED);
        when(payoutRepository.findById(payoutId)).thenReturn(Optional.of(payout));

        String body = """
            {"payoutId":"%s","providerReference":"ref-123","eventStatus":"SETTLED"}
            """.formatted(payoutId);

        mockMvc.perform(post("/api/payouts/webhooks")
                .header("X-Payout-Signature", hmacHex(body, SECRET))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
            .andExpect(status().isOk());

        verify(payoutService, never()).markProcessing(any());
        verify(payoutService, never()).markSettled(any(), eq("ref-123"));
    }

    private static String hmacHex(String payload, String secret) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
    }
}