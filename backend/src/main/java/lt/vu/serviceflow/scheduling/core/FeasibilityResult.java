package lt.vu.serviceflow.scheduling.core;

import java.time.Instant;
import java.util.List;

/**
 * Outcome of checking one assignment. Violations are hard constraints (the assignment is impossible);
 * warnings are soft goals the dispatcher may knowingly ignore (SLA deadline, customer's preferred window).
 */
public record FeasibilityResult(List<Violation> violations, List<String> warnings,
                                long travelMinutesBefore, Instant end) {

    public boolean isFeasible() {
        return violations.isEmpty();
    }
}
