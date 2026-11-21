package lt.vu.serviceflow.scheduling;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import lt.vu.serviceflow.catalog.Skill;
import lt.vu.serviceflow.common.ConflictException;
import lt.vu.serviceflow.common.NotFoundException;
import lt.vu.serviceflow.notifications.NotificationService;
import lt.vu.serviceflow.notifications.NotificationTexts.Cause;
import lt.vu.serviceflow.requests.Actor;
import lt.vu.serviceflow.requests.RequestService;
import lt.vu.serviceflow.requests.RequestStatus;
import lt.vu.serviceflow.requests.RequestStatusHistory;
import lt.vu.serviceflow.requests.RequestStatusHistoryRepository;
import lt.vu.serviceflow.requests.ServiceRequest;
import lt.vu.serviceflow.requests.ServiceRequestDto;
import lt.vu.serviceflow.requests.ServiceRequestRepository;
import lt.vu.serviceflow.resources.TechnicianAvailability;
import lt.vu.serviceflow.resources.TechnicianAvailabilityService;
import lt.vu.serviceflow.scheduling.core.AssignmentProposal;
import lt.vu.serviceflow.scheduling.core.FeasibilityChecker;
import lt.vu.serviceflow.scheduling.core.FeasibilityResult;
import lt.vu.serviceflow.scheduling.core.GeoPoint;
import lt.vu.serviceflow.scheduling.core.TimeRange;
import lt.vu.serviceflow.scheduling.core.Visit;
import lt.vu.serviceflow.scheduling.core.WorkSchedule;
import lt.vu.serviceflow.users.AppUser;
import lt.vu.serviceflow.users.UserRepository;
import lt.vu.serviceflow.workorders.WorkOrderService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Manual assignment by a dispatcher. The service gathers the data, the pure {@link FeasibilityChecker}
 * decides, and only a feasible assignment is saved. The automatic planner will reuse the same check.
 */
@Service
public class AssignmentService {

    private static final int SUGGESTION_STEP_MINUTES = 15;
    private static final int SUGGESTION_DAYS = 10;
    private static final int MAX_SUGGESTIONS = 5;
    private static final DateTimeFormatter LOCAL_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final Set<RequestStatus> ASSIGNABLE =
            EnumSet.of(RequestStatus.NEW, RequestStatus.UNSCHEDULED, RequestStatus.SCHEDULED);

    private final ServiceRequestRepository requests;
    private final RequestStatusHistoryRepository history;
    private final AppointmentRepository appointments;
    private final TechnicianAvailabilityService availability;
    private final SettingsService settings;
    private final UserRepository users;
    private final RequestService requestService;
    private final WorkOrderService workOrders;
    private final NotificationService notifications;
    private final java.time.Clock clock;

    public AssignmentService(ServiceRequestRepository requests, RequestStatusHistoryRepository history,
                             AppointmentRepository appointments, TechnicianAvailabilityService availability,
                             SettingsService settings, UserRepository users, RequestService requestService,
                             WorkOrderService workOrders, NotificationService notifications,
                             java.time.Clock clock) {
        this.requests = requests;
        this.history = history;
        this.appointments = appointments;
        this.availability = availability;
        this.settings = settings;
        this.users = users;
        this.requestService = requestService;
        this.workOrders = workOrders;
        this.notifications = notifications;
        this.clock = clock;
    }

    /** Dry run: tells whether the assignment is possible and why not, without saving anything. */
    @Transactional(readOnly = true)
    public AssignmentCheckDto check(AssignRequest req) {
        ServiceRequest request = findAssignable(req.requestId());
        Context ctx = context(request, req.technicianId(),
                req.startAt().minus(Duration.ofDays(1)), req.startAt().plus(Duration.ofDays(2)));
        return AssignmentCheckDto.from(ctx.evaluate(req.startAt()));
    }

    @Transactional
    public ServiceRequestDto assign(Actor actor, AssignRequest req) {
        ServiceRequest request = findAssignable(req.requestId());
        Context ctx = context(request, req.technicianId(),
                req.startAt().minus(Duration.ofDays(1)), req.startAt().plus(Duration.ofDays(2)));
        FeasibilityResult result = ctx.evaluate(req.startAt());
        if (!result.isFeasible()) {
            throw new AssignmentRejectedException(result.violations());
        }

        Instant now = clock.instant();
        Appointment previous = null;
        if (request.getStatus() == RequestStatus.SCHEDULED) {
            // Reassignment: release the old visit first, going through the allowed status changes.
            previous = appointments.findByRequestIdAndStatusNot(request.getId(), AppointmentStatus.CANCELLED)
                    .orElse(null);
            if (previous != null) {
                previous.cancel();
                appointments.saveAndFlush(previous);
                workOrders.closeFor(previous.getId());
            }
            request.moveTo(RequestStatus.UNSCHEDULED, now);
            history.save(new RequestStatusHistory(request.getId(), RequestStatus.SCHEDULED,
                    RequestStatus.UNSCHEDULED, actor.userId(), now, "Reassigned"));
        }

        String technicianName = userName(req.technicianId());
        String explanation = "Assigned manually by " + userName(actor.userId())
                + "; driving before the visit: " + result.travelMinutesBefore() + " min";
        Appointment created = appointments.save(new Appointment(request.getId(), req.technicianId(), req.startAt(),
                result.end(), (int) result.travelMinutesBefore(), AppointmentStatus.CONFIRMED, true, explanation));
        workOrders.open(created);

        RequestStatus from = request.getStatus();
        request.moveTo(RequestStatus.SCHEDULED, now);
        history.save(new RequestStatusHistory(request.getId(), from, RequestStatus.SCHEDULED, actor.userId(), now,
                "Assigned to " + technicianName + ", " + LOCAL_TIME.format(req.startAt().atZone(ctx.settings().zone()))));
        notifications.visitPlaced(request, created, previous, actor.userId());
        return requestService.get(actor, request.getId());
    }

    @Transactional
    public ServiceRequestDto unassign(Actor actor, Long requestId) {
        ServiceRequest request = requests.findById(requestId)
                .orElseThrow(() -> new NotFoundException("Request " + requestId + " not found"));
        if (request.getStatus() != RequestStatus.SCHEDULED) {
            throw new ConflictException("Only a scheduled request can be unassigned");
        }
        Instant now = clock.instant();
        appointments.findByRequestIdAndStatusNot(requestId, AppointmentStatus.CANCELLED).ifPresent(visit -> {
            visit.cancel();
            workOrders.closeFor(visit.getId());
            notifications.visitCancelled(request, visit, Cause.UNASSIGNED, actor.userId());
        });
        request.moveTo(RequestStatus.UNSCHEDULED, now);
        history.save(new RequestStatusHistory(requestId, RequestStatus.SCHEDULED, RequestStatus.UNSCHEDULED,
                actor.userId(), now, "Unassigned by " + userName(actor.userId())));
        return requestService.get(actor, requestId);
    }

    /** For the next days: the earliest start on each working day that the checker accepts. */
    @Transactional(readOnly = true)
    public List<SuggestionDto> suggestions(Long requestId, Long technicianId) {
        ServiceRequest request = findAssignable(requestId);
        Instant now = clock.instant();
        Context ctx = context(request, technicianId, now.minus(Duration.ofDays(1)),
                now.plus(Duration.ofDays(SUGGESTION_DAYS + 2L)));
        ZoneId zone = ctx.settings().zone();
        long durationMinutes = ctx.duration().toMinutes();
        LocalDate today = now.atZone(zone).toLocalDate();

        List<SuggestionDto> found = new ArrayList<>();
        for (int i = 0; i < SUGGESTION_DAYS && found.size() < MAX_SUGGESTIONS; i++) {
            LocalDate date = today.plusDays(i);
            Optional<WorkSchedule.Hours> hours = ctx.schedule().forDay(date.getDayOfWeek());
            if (hours.isEmpty()) {
                continue;
            }
            LocalTime t = hours.get().start();
            while (true) {
                LocalTime endTime = t.plusMinutes(durationMinutes);
                if (endTime.isBefore(t) || endTime.isAfter(hours.get().end())) {
                    break;
                }
                Instant start = date.atTime(t).atZone(zone).toInstant();
                FeasibilityResult result = ctx.evaluate(start);
                if (result.isFeasible()) {
                    found.add(new SuggestionDto(start, result.end(), result.travelMinutesBefore(), result.warnings()));
                    break;
                }
                LocalTime next = t.plusMinutes(SUGGESTION_STEP_MINUTES);
                if (next.isBefore(t)) {
                    break;
                }
                t = next;
            }
        }
        return found;
    }

    // ------------------------------------------------------------------ helpers

    private ServiceRequest findAssignable(Long requestId) {
        ServiceRequest request = requests.findById(requestId)
                .orElseThrow(() -> new NotFoundException("Request " + requestId + " not found"));
        if (!ASSIGNABLE.contains(request.getStatus())) {
            throw new ConflictException("A request in status " + request.getStatus() + " cannot be assigned");
        }
        return request;
    }

    private String userName(Long userId) {
        return users.findById(userId).map(AppUser::getFullName).orElse("user " + userId);
    }

    /** Loads everything the check needs once, so many candidate times can be tested without more queries. */
    private Context context(ServiceRequest request, Long technicianId, Instant from, Instant to) {
        TechnicianAvailability profile = availability.load(technicianId);
        PlanningSettings planning = settings.planning();

        List<Appointment> existing = appointments
                .findByTechnicianIdAndStatusNotAndStartAtBetweenOrderByStartAt(
                        technicianId, AppointmentStatus.CANCELLED, from, to).stream()
                .filter(a -> !a.getRequestId().equals(request.getId()))   // the visit being replaced does not count
                .toList();
        Map<Long, ServiceRequest> requestsById = requests
                .findAllById(existing.stream().map(Appointment::getRequestId).toList()).stream()
                .collect(Collectors.toMap(ServiceRequest::getId, r -> r));
        List<Visit> others = existing.stream()
                .map(a -> {
                    ServiceRequest r = requestsById.get(a.getRequestId());
                    return new Visit(a.getStartAt(), a.getEndAt(), new GeoPoint(r.getLatitude(), r.getLongitude()));
                })
                .toList();

        Map<DayOfWeek, WorkSchedule.Hours> days = new EnumMap<>(DayOfWeek.class);
        for (TechnicianAvailability.Day d : profile.workingDays()) {
            days.put(DayOfWeek.of(d.weekday()), new WorkSchedule.Hours(d.start(), d.end()));
        }
        List<TimeRange> absences = profile.absences().stream()
                .map(a -> new TimeRange(a.start(), a.end()))
                .toList();
        Set<String> required = request.getServiceType().getSkills().stream()
                .map(Skill::getCode)
                .collect(Collectors.toSet());
        Duration duration = Duration.ofMinutes(request.getServiceType().getDefaultDurationMin());

        return new Context(clock.instant(), planning, profile, new WorkSchedule(days), absences, others,
                required, request, duration);
    }

    /** One technician and one request, ready to evaluate any start time. */
    private record Context(Instant now, PlanningSettings settings, TechnicianAvailability profile,
                           WorkSchedule schedule, List<TimeRange> absences, List<Visit> others,
                           Set<String> required, ServiceRequest request, Duration duration) {

        FeasibilityResult evaluate(Instant start) {
            return FeasibilityChecker.check(new AssignmentProposal(now, settings.zone(), profile.active(),
                    profile.skillCodes(), required,
                    new GeoPoint(profile.homeLatitude(), profile.homeLongitude()), schedule, absences, others,
                    new GeoPoint(request.getLatitude(), request.getLongitude()), start, duration,
                    settings.travel(), request.getSlaDeadline(), request.getPreferredFrom(), request.getPreferredTo()));
        }
    }
}
