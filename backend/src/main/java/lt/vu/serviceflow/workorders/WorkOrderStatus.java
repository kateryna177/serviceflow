package lt.vu.serviceflow.workorders;

import java.util.EnumSet;
import java.util.Set;

/**
 * Life cycle of a work order (requirement FR-11): NEW, then ASSIGNED to a visit, then IN_PROGRESS and COMPLETED.
 * An order that has not been started can be cancelled together with its visit.
 */
public enum WorkOrderStatus {
    NEW,
    ASSIGNED,
    IN_PROGRESS,
    COMPLETED,
    CANCELLED;

    public Set<WorkOrderStatus> allowedNext() {
        return switch (this) {
            case NEW -> EnumSet.of(ASSIGNED, CANCELLED);
            case ASSIGNED -> EnumSet.of(IN_PROGRESS, CANCELLED);
            case IN_PROGRESS -> EnumSet.of(COMPLETED);
            case COMPLETED, CANCELLED -> EnumSet.noneOf(WorkOrderStatus.class);
        };
    }

    public boolean canMoveTo(WorkOrderStatus next) {
        return allowedNext().contains(next);
    }
}
