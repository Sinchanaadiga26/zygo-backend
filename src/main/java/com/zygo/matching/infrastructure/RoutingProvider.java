package com.zygo.matching.infrastructure;

public interface RoutingProvider {
    RouteResult computeRoute(double originLat, double originLng, double destLat, double destLng);
    record RouteResult(double distanceKm, String linestringWkt) {}
}
