package lt.vu.serviceflow.scheduling.core;

/**
 * Travel time between two points (section 2.5 of the thesis): straight-line distance (haversine)
 * multiplied by a road factor and divided by an average speed. There is no real traffic data.
 */
public record TravelModel(double averageSpeedKmh, double roadFactor) {

    private static final double EARTH_RADIUS_KM = 6371.0088;

    public TravelModel {
        if (averageSpeedKmh <= 0 || roadFactor < 1) {
            throw new IllegalArgumentException("speed must be positive and the road factor at least 1");
        }
    }

    /** Great-circle distance in kilometres. */
    public static double haversineKm(GeoPoint a, GeoPoint b) {
        double lat1 = Math.toRadians(a.latitude());
        double lat2 = Math.toRadians(b.latitude());
        double dLat = lat2 - lat1;
        double dLon = Math.toRadians(b.longitude() - a.longitude());
        double h = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(lat1) * Math.cos(lat2) * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return 2 * EARTH_RADIUS_KM * Math.asin(Math.sqrt(h));
    }

    /** Whole minutes, rounded up, so a plan never assumes the technician is faster than the model says. */
    public long minutes(GeoPoint from, GeoPoint to) {
        double roadKm = haversineKm(from, to) * roadFactor;
        return (long) Math.ceil(roadKm / averageSpeedKmh * 60.0);
    }
}
