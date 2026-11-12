package lt.vu.serviceflow.requests;

import java.time.Duration;
import java.time.Instant;

/**
 * Priority weight and SLA deadline of a request (section 2.5 of the thesis).
 * Pure functions with no framework dependencies, so they are easy to test.
 */
public final class PriorityPolicy {

    private PriorityPolicy() {
    }

    /** w_r = base priority of the service (1-5) times the urgency factor (1, 3, 9). */
    public static int weight(int basePriority, Urgency urgency) {
        return basePriority * urgency.weightFactor();
    }

    /** e_r = creation time + SLA of the service, shortened for urgent requests (x1, x0.5, x0.25). */
    public static Instant slaDeadline(Instant createdAt, int slaHours, Urgency urgency) {
        long minutes = Math.round(slaHours * 60 * urgency.slaFactor());
        return createdAt.plus(Duration.ofMinutes(minutes));
    }
}
