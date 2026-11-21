package lt.vu.serviceflow.notifications;

/**
 * Delivery status (the values are fixed by a CHECK constraint in the database). An in-app notification is
 * delivered the moment it is saved, so it is created as SENT. PENDING and FAILED are kept for a channel that can
 * fail, such as e-mail, which is a possible extension (see ADR 0005).
 */
public enum NotificationStatus {
    PENDING,
    SENT,
    FAILED
}
