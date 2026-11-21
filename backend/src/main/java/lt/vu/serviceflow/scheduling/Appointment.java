package lt.vu.serviceflow.scheduling;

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

/**
 * A technician's visit for one request. The database forbids overlapping active visits of the same
 * technician and more than one active visit per request, whatever the application code does.
 */
@Entity
@Table(name = "appointment")
public class Appointment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "request_id", nullable = false)
    private Long requestId;

    @Column(name = "technician_id", nullable = false)
    private Long technicianId;

    @Column(name = "schedule_run_id")
    private Long scheduleRunId;

    @Column(name = "start_at", nullable = false)
    private Instant startAt;

    @Column(name = "end_at", nullable = false)
    private Instant endAt;

    @Column(name = "travel_minutes_before", nullable = false)
    private int travelMinutesBefore;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AppointmentStatus status;

    /** A locked visit was fixed by a person and must not be moved by the automatic planner. */
    @Column(nullable = false)
    private boolean locked;

    private String explanation;

    protected Appointment() {
        // required by JPA
    }

    public Appointment(Long requestId, Long technicianId, Instant startAt, Instant endAt,
                       int travelMinutesBefore, AppointmentStatus status, boolean locked, String explanation) {
        this.requestId = requestId;
        this.technicianId = technicianId;
        this.startAt = startAt;
        this.endAt = endAt;
        this.travelMinutesBefore = travelMinutesBefore;
        this.status = status;
        this.locked = locked;
        this.explanation = explanation;
    }

    /** A visit created by an automatic planning run: it remembers the run and may be moved by a later run. */
    public Appointment(Long requestId, Long technicianId, Instant startAt, Instant endAt,
                       int travelMinutesBefore, AppointmentStatus status, boolean locked, String explanation,
                       Long scheduleRunId) {
        this(requestId, technicianId, startAt, endAt, travelMinutesBefore, status, locked, explanation);
        this.scheduleRunId = scheduleRunId;
    }

    /** Only a visit that has not started can be cancelled. */
    public void cancel() {
        if (status != AppointmentStatus.PROPOSED && status != AppointmentStatus.CONFIRMED) {
            throw new ConflictException("A visit in status " + status + " cannot be cancelled");
        }
        this.status = AppointmentStatus.CANCELLED;
    }

    /** The technician arrives and begins the work. */
    public void start() {
        if (status != AppointmentStatus.CONFIRMED) {
            throw new ConflictException("A visit in status " + status + " cannot be started");
        }
        this.status = AppointmentStatus.IN_PROGRESS;
    }

    /** The work is finished. */
    public void complete() {
        if (status != AppointmentStatus.IN_PROGRESS) {
            throw new ConflictException("A visit in status " + status + " cannot be completed");
        }
        this.status = AppointmentStatus.DONE;
    }

    public Long getId() { return id; }
    public Long getRequestId() { return requestId; }
    public Long getTechnicianId() { return technicianId; }
    public Long getScheduleRunId() { return scheduleRunId; }
    public Instant getStartAt() { return startAt; }
    public Instant getEndAt() { return endAt; }
    public int getTravelMinutesBefore() { return travelMinutesBefore; }
    public AppointmentStatus getStatus() { return status; }
    public boolean isLocked() { return locked; }
    public String getExplanation() { return explanation; }
}
