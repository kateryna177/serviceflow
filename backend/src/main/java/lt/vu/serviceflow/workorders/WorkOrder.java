package lt.vu.serviceflow.workorders;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import lt.vu.serviceflow.common.ConflictException;

/** The record of the work done during one visit. One visit has at most one work order. */
@Entity
@Table(name = "work_order")
public class WorkOrder {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "appointment_id", nullable = false)
    private Long appointmentId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private WorkOrderStatus status = WorkOrderStatus.NEW;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "work_summary")
    private String workSummary;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected WorkOrder() {
        // required by JPA
    }

    public WorkOrder(Long appointmentId, Instant now) {
        this.appointmentId = appointmentId;
        this.createdAt = now;
    }

    private void moveTo(WorkOrderStatus next) {
        if (!status.canMoveTo(next)) {
            throw new ConflictException("A work order in status " + status + " cannot become " + next);
        }
        this.status = next;
    }

    public void assign() {
        moveTo(WorkOrderStatus.ASSIGNED);
    }

    public void start(Instant now) {
        moveTo(WorkOrderStatus.IN_PROGRESS);
        this.startedAt = now;
    }

    public void complete(String summary, Instant now) {
        moveTo(WorkOrderStatus.COMPLETED);
        this.workSummary = summary;
        this.completedAt = now;
    }

    public void cancel() {
        moveTo(WorkOrderStatus.CANCELLED);
    }

    public Long getId() { return id; }
    public Long getAppointmentId() { return appointmentId; }
    public WorkOrderStatus getStatus() { return status; }
    public Instant getStartedAt() { return startedAt; }
    public Instant getCompletedAt() { return completedAt; }
    public String getWorkSummary() { return workSummary; }
    public Instant getCreatedAt() { return createdAt; }
}
