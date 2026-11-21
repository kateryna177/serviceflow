package lt.vu.serviceflow.scheduling;

import java.time.Instant;
import java.util.List;
import lt.vu.serviceflow.scheduling.core.FeasibilityResult;
import lt.vu.serviceflow.scheduling.core.Violation;

public record AssignmentCheckDto(boolean feasible, List<Violation> violations, List<String> warnings,
                                 Instant endAt, long travelMinutesBefore) {

    static AssignmentCheckDto from(FeasibilityResult r) {
        return new AssignmentCheckDto(r.isFeasible(), r.violations(), r.warnings(), r.end(), r.travelMinutesBefore());
    }
}
