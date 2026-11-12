package lt.vu.serviceflow.requests;

import java.util.EnumSet;
import java.util.Set;

/** Life cycle of a service request. The allowed moves are the single source of truth for status changes. */
public enum RequestStatus {
    NEW,
    UNSCHEDULED,
    SCHEDULED,
    IN_PROGRESS,
    COMPLETED,
    CANCELLED;

    public Set<RequestStatus> allowedNext() {
        return switch (this) {
            case NEW -> EnumSet.of(SCHEDULED, UNSCHEDULED, CANCELLED);
            case UNSCHEDULED -> EnumSet.of(SCHEDULED, CANCELLED);
            case SCHEDULED -> EnumSet.of(IN_PROGRESS, UNSCHEDULED, CANCELLED);
            case IN_PROGRESS -> EnumSet.of(COMPLETED);
            case COMPLETED, CANCELLED -> EnumSet.noneOf(RequestStatus.class);
        };
    }

    public boolean canMoveTo(RequestStatus next) {
        return allowedNext().contains(next);
    }
}
