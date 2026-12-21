package com.zygo.safety.api;

import java.util.UUID;

public record SosTriggeredEvent(UUID incidentId, UUID userId, UUID rideId, double lat, double lng) {}
