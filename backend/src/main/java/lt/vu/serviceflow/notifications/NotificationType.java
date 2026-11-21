package lt.vu.serviceflow.notifications;

/** What happened to a visit. The same type is sent to the customer and to the technician, with different texts. */
public enum NotificationType {
    /** A visit was planned for a request. */
    VISIT_SCHEDULED,
    /** An existing visit got another time or another technician. */
    VISIT_RESCHEDULED,
    /** A visit was cancelled and nothing replaces it (yet). */
    VISIT_CANCELLED
}
