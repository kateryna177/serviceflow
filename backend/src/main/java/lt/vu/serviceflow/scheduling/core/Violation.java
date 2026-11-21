package lt.vu.serviceflow.scheduling.core;

/** A hard constraint that an assignment breaks. */
public record Violation(Type type, String message) {

    public enum Type {
        START_IN_PAST,
        TECHNICIAN_INACTIVE,
        MISSING_SKILL,
        OUTSIDE_WORKING_HOURS,
        ABSENCE,
        OVERLAP,
        TRAVEL_FROM_PREVIOUS,
        TRAVEL_FROM_HOME,
        TRAVEL_TO_NEXT
    }
}
