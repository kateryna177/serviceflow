package lt.vu.serviceflow.scheduling.core;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import lt.vu.serviceflow.scheduling.core.Violation.Type;

/**
 * Hard constraints of the scheduling model (section 2.5): skills (C2), working hours and absences (C3),
 * no overlapping jobs (C4) and enough time to drive between jobs. The same check is used by manual
 * assignment now and by the automatic planner later.
 */
public final class FeasibilityChecker {

    private FeasibilityChecker() {
    }

    public static FeasibilityResult check(AssignmentProposal p) {
        List<Violation> violations = new ArrayList<>();
        List<String> warnings = new ArrayList<>();

        Instant start = p.start();
        Instant end = start.plus(p.duration());
        ZonedDateTime zonedStart = start.atZone(p.zone());
        ZonedDateTime zonedEnd = end.atZone(p.zone());
        LocalDate day = zonedStart.toLocalDate();

        if (start.isBefore(p.now())) {
            violations.add(new Violation(Type.START_IN_PAST, "The start time is in the past"));
        }
        if (!p.technicianActive()) {
            violations.add(new Violation(Type.TECHNICIAN_INACTIVE, "The technician is not active"));
        }

        Set<String> missing = new TreeSet<>(p.requiredSkills());
        missing.removeAll(p.technicianSkills());
        if (!missing.isEmpty()) {
            violations.add(new Violation(Type.MISSING_SKILL, "The technician lacks the required skills: " + String.join(", ", missing)));
        }

        Optional<WorkSchedule.Hours> hours = p.schedule().forDay(zonedStart.getDayOfWeek());
        if (hours.isEmpty()) {
            violations.add(new Violation(Type.OUTSIDE_WORKING_HOURS,
                    "The technician does not work on " + zonedStart.getDayOfWeek()));
        } else {
            WorkSchedule.Hours h = hours.get();
            boolean sameDay = zonedEnd.toLocalDate().equals(day);
            if (!sameDay || zonedStart.toLocalTime().isBefore(h.start()) || zonedEnd.toLocalTime().isAfter(h.end())) {
                violations.add(new Violation(Type.OUTSIDE_WORKING_HOURS,
                        "The visit does not fit into the working hours " + h.start() + "-" + h.end()));
            }
        }

        for (TimeRange absence : p.absences()) {
            if (absence.overlaps(start, end)) {
                violations.add(new Violation(Type.ABSENCE, "The technician is absent during this time"));
                break;
            }
        }
        for (Visit other : p.otherVisits()) {
            if (other.overlaps(start, end)) {
                violations.add(new Violation(Type.OVERLAP, "The technician already has a job at this time"));
                break;
            }
        }

        // Neighbouring jobs on the same day: the technician must have time to drive between them.
        Visit previous = null;
        Visit next = null;
        for (Visit other : p.otherVisits()) {
            if (!other.start().atZone(p.zone()).toLocalDate().equals(day)) {
                continue;
            }
            if (!other.end().isAfter(start)) {
                if (previous == null || other.end().isAfter(previous.end())) {
                    previous = other;
                }
            } else if (!other.start().isBefore(end)) {
                if (next == null || other.start().isBefore(next.start())) {
                    next = other;
                }
            }
        }

        long travelBefore;
        if (previous != null) {
            travelBefore = p.travel().minutes(previous.location(), p.location());
            long available = Duration.between(previous.end(), start).toMinutes();
            if (available < travelBefore) {
                violations.add(new Violation(Type.TRAVEL_FROM_PREVIOUS, "Driving from the previous job takes "
                        + travelBefore + " min, but only " + available + " min are available"));
            }
        } else {
            travelBefore = p.travel().minutes(p.home(), p.location());
            if (hours.isPresent()) {
                Instant dayStart = day.atTime(hours.get().start()).atZone(p.zone()).toInstant();
                long available = Duration.between(dayStart, start).toMinutes();
                // A start before the workday is already reported as outside working hours.
                if (!start.isBefore(dayStart) && available < travelBefore) {
                    violations.add(new Violation(Type.TRAVEL_FROM_HOME, "The day starts at the technician's home: driving takes "
                            + travelBefore + " min, but only " + available + " min remain after the start of the workday"));
                }
            }
        }
        if (next != null) {
            long needed = p.travel().minutes(p.location(), next.location());
            long available = Duration.between(end, next.start()).toMinutes();
            if (available < needed) {
                violations.add(new Violation(Type.TRAVEL_TO_NEXT, "The technician could not reach the next job in time: driving takes "
                        + needed + " min, but only " + available + " min are between the jobs"));
            }
        }

        // Soft goals: reported, but they do not make the assignment impossible.
        if (start.isAfter(p.slaDeadline())) {
            warnings.add("The visit starts " + minutesText(Duration.between(p.slaDeadline(), start).toMinutes())
                    + " after the SLA deadline");
        }
        boolean beforeWindow = p.preferredFrom() != null && start.isBefore(p.preferredFrom());
        boolean afterWindow = p.preferredTo() != null && end.isAfter(p.preferredTo());
        if (beforeWindow || afterWindow) {
            warnings.add("The visit is outside the customer's preferred time window");
        }

        return new FeasibilityResult(List.copyOf(violations), List.copyOf(warnings), travelBefore, end);
    }

    private static String minutesText(long minutes) {
        return minutes < 60 ? minutes + " min" : (minutes / 60) + " h " + (minutes % 60) + " min";
    }
}
