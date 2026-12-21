package com.zygo.chat.web;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.SendTo;
import org.springframework.stereotype.Controller;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Controller
public class ChatWsController {
    private final JdbcTemplate jdbc;

    public ChatWsController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public record ChatPayload(UUID senderId, String message) {}

    @MessageMapping("/rides/{rideId}/chat")
    @SendTo("/topic/rides/{rideId}/chat")
    public Map<String, Object> send(@DestinationVariable String rideId, ChatPayload payload) {
        try {
            jdbc.update(
                    "INSERT INTO chat_messages (id, ride_id, sender_id, content) VALUES (?, ?, ?, ?)",
                    UUID.randomUUID(), UUID.fromString(rideId), payload.senderId(), payload.message()
            );
        } catch (Exception ignored) {
        }
        return Map.of(
                "rideId", rideId,
                "senderId", payload.senderId(),
                "message", payload.message(),
                "sentAt", Instant.now().toString()
        );
    }
}
