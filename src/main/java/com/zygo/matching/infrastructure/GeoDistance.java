package com.zygo.matching.infrastructure;

import com.zygo.matching.api.GeoMath;

public final class GeoDistance {
    private GeoDistance() {
    }

    public static double haversineKm(double lat1, double lon1, double lat2, double lon2) {
        return GeoMath.haversineKm(lat1, lon1, lat2, lon2);
    }
}