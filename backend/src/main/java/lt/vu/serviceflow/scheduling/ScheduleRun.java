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
import java.time.LocalDate;

/**
 * One execution of the automatic planner. The visits it created point back to it (appointment.schedule_run_id),
 * so it is always possible to see which plan a visit came from.
 */
@Entity
@Table(name = "schedule_run")
public class ScheduleRun {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "planning_date", nullable = false)
    private LocalDate planningDate;

    /** HEURISTIC now; OPTIMIZED is reserved for the optional solver. */
    @Column(nullable = false)
    private String algorithm;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ScheduleRunStatus status;

    @Column(name = "created_by")
    private Long createdBy;

    @Column(name = "started_at", nullable = false)
    private Instant startedAt;

    @Column(name = "finished_at")
    private Instant finishedAt;

    protected ScheduleRun() {
        // required by JPA
    }

    public ScheduleRun(LocalDate planningDate, String algorithm, Long createdBy, Instant now) {
        this.planningDate = planningDate;
        this.algorithm = algorithm;
        this.status = ScheduleRunStatus.RUNNING;
        this.createdBy = createdBy;
        this.startedAt = now;
    }

    /** The plan was applied: the visits are saved and the requests are scheduled. */
    public void confirm(Instant now) {
        this.status = ScheduleRunStatus.CONFIRMED;
        this.finishedAt = now;
    }

    public Long getId() { return id; }
    public LocalDate getPlanningDate() { return planningDate; }
    public String getAlgorithm() { return algorithm; }
    public ScheduleRunStatus getStatus() { return status; }
    public Long getCreatedBy() { return createdBy; }
    public Instant getStartedAt() { return startedAt; }
    public Instant getFinishedAt() { return finishedAt; }
}
