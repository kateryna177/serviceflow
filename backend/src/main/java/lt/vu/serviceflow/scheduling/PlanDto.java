package lt.vu.serviceflow.scheduling;

import java.time.Instant;
import java.util.List;
import lt.vu.serviceflow.scheduling.core.ConstructiveScheduler.Metrics;

/**
 * Result of a planning run or of a preview. {@code runId} is null for a preview, because nothing is saved then.
 */
public record PlanDto(Long runId, boolean applied, Instant generatedAt, String strategy, int horizonDays,
                      List<PlacementDto> placements, List<UnplacedDto> unplaced, Metrics metrics) {

    public record PlacementDto(Long requestId, String serviceType, String city, int priorityWeight,
                               Instant slaDeadline, Long technicianId, String technicianName, Instant startAt,
                               Instant endAt, long travelMinutesBefore, long addedTravelMinutes, boolean slaMet,
                               boolean inPreferredWindow, List<String> warnings, String explanation) {
    }

    public record UnplacedDto(Long requestId, String serviceType, String city, int priorityWeight,
                              String reason, String message) {
    }
}
