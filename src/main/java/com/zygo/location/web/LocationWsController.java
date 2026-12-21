package com.zygo.location.web;

import org.springframework.data.geo.Point;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.SendTo;
import org.springframework.stereotype.Controller;

import java.util.Map;

@Controller
public class LocationWsController {
    private final StringRedisTemplate redis;

    public LocationWsController(StringRedisTemplate redis) {
        this.redis = redis;
    }

    public record GpsPing(double lat, double lng, double bearing, double speedKmh, long ts) {}

    @MessageMapping("/rides/{rideId}/location")
    @SendTo("/topic/rides/{rideId}/location")
    public Map<String, Object> streamLocation(@DestinationVariable String rideId, GpsPing ping) {
        redis.opsForGeo().add("geo:active_rides", new Point(ping.lng(), ping.lat()), rideId);
        return Map.of(
                "rideId", rideId,
                "lat", ping.lat(),
                "lng", ping.lng(),
                "bearing", ping.bearing(),
                "speedKmh", ping.speedKmh(),
                "ts", ping.ts()
        );
    }
}
