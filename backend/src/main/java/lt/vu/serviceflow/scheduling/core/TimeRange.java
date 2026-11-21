package lt.vu.serviceflow.scheduling.core;

import java.time.Instant;

/** A half-open period [start, end). */
public record TimeRange(Instant start, Instant end) {

    public boolean overlaps(Instant otherStart, Instant otherEnd) {
        return start.isBefore(otherEnd) && otherStart.isBefore(end);
    }
}
