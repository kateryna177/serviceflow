package lt.vu.serviceflow.scheduling.core;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;

/**
 * Everything needed to decide whether a technician can do a job at a given time.
 * It is plain data, so the check can be tested without a database or a framework.
 */
public record AssignmentProposal(
        Instant now,
        ZoneId zone,
        boolean technicianActive,
        Set<String> technicianSkills,
        Set<String> requiredSkills,
        GeoPoint home,
        WorkSchedule schedule,
        List<TimeRange> absences,
        List<Visit> otherVisits,
        GeoPoint location,
        Instant start,
        Duration duration,
        TravelModel travel,
        Instant slaDeadline,
        Instant preferredFrom,
        Instant preferredTo) {
}
