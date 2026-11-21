package lt.vu.serviceflow.scheduling.core;

import java.time.Instant;

/** A job of a technician at a place: [start, end) at location. */
public record Visit(Instant start, Instant end, GeoPoint location) {

    public boolean overlaps(Instant otherStart, Instant otherEnd) {
        return start.isBefore(otherEnd) && otherStart.isBefore(end);
    }
}
