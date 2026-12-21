package com.zygo.safety.service;

import com.zygo.safety.api.SosTriggeredEvent;
import com.zygo.safety.web.SafetyController.SosReq;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class SafetyService {

    private final JdbcTemplate jdbc;
    private final ApplicationEventPublisher events;

    public SafetyService(JdbcTemplate jdbc, ApplicationEventPublisher events) {
        this.jdbc = jdbc;
        this.events = events;
    }

    @Transactional
    public UUID triggerSos(UUID userId, SosReq req) {
        UUID incidentId = UUID.randomUUID();
        jdbc.update(
                "INSERT INTO sos_incidents (id, user_id, ride_id, lat, lng, notes, status) VALUES (?, ?, ?, ?, ?, ?, 'OPEN')",
                incidentId, userId, req.rideId(), req.lat(), req.lng(), req.notes()
        );
        events.publishEvent(new SosTriggeredEvent(
                incidentId, userId, req.rideId(), req.lat(), req.lng()
        ));
        return incidentId;
    }
}