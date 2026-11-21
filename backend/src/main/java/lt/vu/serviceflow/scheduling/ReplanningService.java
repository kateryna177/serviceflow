package lt.vu.serviceflow.scheduling;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import lt.vu.serviceflow.common.NotFoundException;
import lt.vu.serviceflow.requests.Actor;
import lt.vu.serviceflow.requests.RequestStatus;
import lt.vu.serviceflow.requests.RequestStatusHistory;
import lt.vu.serviceflow.requests.RequestStatusHistoryRepository;
import lt.vu.serviceflow.requests.ServiceRequest;
import lt.vu.serviceflow.requests.ServiceRequestRepository;
import lt.vu.serviceflow.workorders.WorkOrderService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reacts when the plan stops being valid. Today the trigger is an absence of a technician: the visits of that
 * technician that fall into the absence and were created by the automatic planner are released and planned again;
 * visits fixed by hand are not moved (the dispatcher decided them) and are reported as "needs attention".
 */
@Service
public class ReplanningService {

    /** A visit that the absence touches. */
    public record AffectedVisit(Long requestId, Instant startAt, Instant endAt) {
    }

    /**
     * @param releasedRequestIds requests whose automatic visit was released
     * @param needsAttention     manual visits inside the absence: the system does not move them
     * @param plan               result of planning the released requests again (null if nothing was released)
     */
    public record ReplanReport(List<Long> releasedRequestIds, List<AffectedVisit> needsAttention, PlanDto plan) {
    }

    private final AppointmentRepository appointments;
    private final ServiceRequestRepository requests;
    private final RequestStatusHistoryRepository history;
    private final WorkOrderService workOrders;
    private final PlanningService planning;
    private final Clock clock;

    public ReplanningService(AppointmentRepository appointments, ServiceRequestRepository requests,
                             RequestStatusHistoryRepository history, WorkOrderService workOrders,
                             PlanningService planning, Clock clock) {
        this.appointments = appointments;
        this.requests = requests;
        this.history = history;
        this.workOrders = workOrders;
        this.planning = planning;
        this.clock = clock;
    }

    /** Call after an absence of the technician was saved. */
    @Transactional
    public ReplanReport onAbsence(Actor actor, Long technicianId, Instant from, Instant to) {
        Instant now = clock.instant();
        // A visit lasts less than a day, so one day of margin finds every visit that reaches into the absence.
        List<Appointment> nearby = appointments.findByTechnicianIdAndStatusNotAndStartAtBetweenOrderByStartAt(
                technicianId, AppointmentStatus.CANCELLED, from.minus(Duration.ofDays(1)), to);

        List<Appointment> toRelease = new ArrayList<>();
        List<AffectedVisit> needsAttention = new ArrayList<>();
        for (Appointment a : nearby) {
            boolean notStarted = a.getStatus() == AppointmentStatus.CONFIRMED || a.getStatus() == AppointmentStatus.PROPOSED;
            boolean overlaps = a.getStartAt().isBefore(to) && a.getEndAt().isAfter(from) && a.getEndAt().isAfter(now);
            if (!notStarted || !overlaps) {
                continue;
            }
            if (a.isLocked()) {
                needsAttention.add(new AffectedVisit(a.getRequestId(), a.getStartAt(), a.getEndAt()));
            } else {
                toRelease.add(a);
            }
        }
        if (toRelease.isEmpty()) {
            return new ReplanReport(List.of(), needsAttention, null);
        }

        List<Long> released = new ArrayList<>();
        for (Appointment visit : toRelease) {
            ServiceRequest request = requests.findById(visit.getRequestId()).orElseThrow(
                    () -> new NotFoundException("Request " + visit.getRequestId() + " not found"));
            visit.cancel();
            workOrders.closeFor(visit.getId());
            request.moveTo(RequestStatus.UNSCHEDULED, now);
            history.save(new RequestStatusHistory(request.getId(), RequestStatus.SCHEDULED, RequestStatus.UNSCHEDULED,
                    actor.userId(), now, "Visit released: the technician is absent"));
            released.add(request.getId());
        }
        appointments.flush();

        PlanDto plan = planning.run(actor, new PlanCommand(null, null, false, Set.copyOf(released)), toRelease);
        return new ReplanReport(List.copyOf(released), needsAttention, plan);
    }
}
