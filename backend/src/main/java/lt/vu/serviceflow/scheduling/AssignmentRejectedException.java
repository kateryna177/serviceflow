package lt.vu.serviceflow.scheduling;

import java.util.List;
import lt.vu.serviceflow.scheduling.core.Violation;

/** The requested assignment breaks hard scheduling constraints (HTTP 422). */
public class AssignmentRejectedException extends RuntimeException {

    private final List<Violation> violations;

    public AssignmentRejectedException(List<Violation> violations) {
        super("The assignment breaks scheduling constraints");
        this.violations = List.copyOf(violations);
    }

    public List<Violation> getViolations() {
        return violations;
    }
}
