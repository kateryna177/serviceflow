package lt.vu.serviceflow.scheduling;

/** Life cycle of an automatic planning run (the database allows exactly these values). */
public enum ScheduleRunStatus {
    RUNNING,
    PROPOSED,
    CONFIRMED,
    FAILED,
    DISCARDED
}
