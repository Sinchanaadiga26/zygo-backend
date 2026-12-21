package com.zygo.matching.infrastructure;

import org.springframework.stereotype.Component;

@Component
public class OsrmRoutingClient implements RoutingProvider {
    @Override
    public RouteResult computeRoute(double originLat, double originLng, double destLat, double destLng) {
        double km = haversineKm(originLat, originLng, destLat, destLng) * 1.25;
        String wkt = String.format("LINESTRING(%f %f, %f %f)", originLng, originLat, destLng, destLat);
        return new RouteResult(Math.round(km * 10.0) / 10.0, wkt);
    }

    private double haversineKm(double lat1, double lon1, double lat2, double lon2) {
        double r = 6371.0;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return r * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }
}
