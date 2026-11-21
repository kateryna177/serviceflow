package lt.vu.serviceflow.scheduling;

import java.time.Clock;
import java.time.Duration;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lt.vu.serviceflow.catalog.Skill;
import lt.vu.serviceflow.requests.Actor;
import lt.vu.serviceflow.requests.RequestStatus;
import lt.vu.serviceflow.requests.RequestStatusHistory;
import lt.vu.serviceflow.requests.RequestStatusHistoryRepository;
import lt.vu.serviceflow.requests.ServiceRequest;
import lt.vu.serviceflow.requests.ServiceRequestRepository;
import lt.vu.serviceflow.resources.Technician;
import lt.vu.serviceflow.resources.TechnicianAvailability;
import lt.vu.serviceflow.resources.TechnicianAvailabilityService;
import lt.vu.serviceflow.resources.TechnicianRepository;
import lt.vu.serviceflow.scheduling.core.ConstructiveScheduler;
import lt.vu.serviceflow.scheduling.core.ConstructiveScheduler.Config;
import lt.vu.serviceflow.scheduling.core.ConstructiveScheduler.Placement;
import lt.vu.serviceflow.scheduling.core.ConstructiveScheduler.Plan;
import lt.vu.serviceflow.scheduling.core.ConstructiveScheduler.PlanRequest;
import lt.vu.serviceflow.scheduling.core.ConstructiveScheduler.PlanTechnician;
import lt.vu.serviceflow.scheduling.core.ConstructiveScheduler.Unplaced;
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
 * Automatic planning (requirement FR-07). The service gathers the open requests, the technicians and the visits that
 * are already fixed, lets the pure {@link ConstructiveScheduler} build a plan, and either only shows it (preview) or
 * saves it (run): visits, work orders and request statuses change in one transaction, so a plan is applied entirely
 * or not at all. Visits that exist are never moved; the planner works around them.
 */
@Service
public class PlanningService {

    private static final DateTimeFormatter LOCAL_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final Set<RequestStatus> PLANNABLE = EnumSet.of(RequestStatus.NEW, RequestStatus.UNSCHEDULED);
    private static final int STEP_MINUTES = 15;

    private final ServiceRequestRepository requests;
    private final RequestStatusHistoryRepository history;
    private final AppointmentRepository appointments;
    private final ScheduleRunRepository runs;
    private final TechnicianRepository technicians;
    private final TechnicianAvailabilityService availability;
    private final SettingsService settings;
    private final UserRepository users;
    private final WorkOrderService workOrders;
    private final Clock clock;

    public PlanningService(ServiceRequestRepository requests, RequestStatusHistoryRepository history,
                           AppointmentRepository appointments, ScheduleRunRepository runs,
                           TechnicianRepository technicians, TechnicianAvailabilityService availability,
                           SettingsService settings, UserRepository users, WorkOrderService workOrders,
                           Clock clock) {
        this.requests = requests;
        this.history = history;
        this.appointments = appointments;
        this.runs = runs;
        this.technicians = technicians;
        this.availability = availability;
        this.settings = settings;
        this.users = users;
        this.workOrders = workOrders;
        this.clock = clock;
    }

    /** Builds a plan and shows it; nothing is saved. */
    @Transactional(readOnly = true)
    public PlanDto preview(PlanCommand command) {
        Computation c = compute(command);
        return toDto(null, false, c);
    }

    /** Builds a plan and applies it. */
    @Transactional
    public PlanDto run(Actor actor, PlanCommand command) {
        Computation c = compute(command);
        Instant now = clock.instant();

        ScheduleRun run = runs.save(new ScheduleRun(now.atZone(c.zone()).toLocalDate(), "HEURISTIC", actor.userId(), now));
        for (Placement p : c.plan.placements()) {
            ServiceRequest request = c.requestsById.get(p.requestId());
            String explanation = "Automatic plan #" + run.getId() + " (" + c.strategyName + "). " + p.explanation();
            Appointment visit = new Appointment(request.getId(), p.technicianId(), p.start(), p.end(),
                    (int) p.travelMinutesBefore(), AppointmentStatus.CONFIRMED, false, explanation, run.getId());
            Appointment saved = appointments.saveAndFlush(visit);   // the database re-checks that nothing overlaps
            workOrders.open(saved);

            RequestStatus from = request.getStatus();
            request.moveTo(RequestStatus.SCHEDULED, now);
            history.save(new RequestStatusHistory(request.getId(), from, RequestStatus.SCHEDULED, actor.userId(), now,
                    "Planned automatically (run #" + run.getId() + ") for " + p.technicianName() + ", "
                            + LOCAL_TIME.format(p.start().atZone(c.zone()))));
        }
        for (Unplaced u : c.plan.unplaced()) {
            ServiceRequest request = c.requestsById.get(u.requestId());
            if (request.getStatus() == RequestStatus.NEW) {
                request.moveTo(RequestStatus.UNSCHEDULED, now);
                history.save(new RequestStatusHistory(request.getId(), RequestStatus.NEW, RequestStatus.UNSCHEDULED,
                        actor.userId(), now, "Could not be planned (run #" + run.getId() + "): " + u.message()));
            }
        }
        run.confirm(clock.instant());
        runs.save(run);
        return toDto(run.getId(), true, c);
    }

    // ------------------------------------------------------------------ data gathering

    private record Computation(Plan plan, Map<Long, ServiceRequest> requestsById, ZoneId zone,
                               String strategyName, int horizonDays, Instant now) {
    }

    private Computation compute(PlanCommand command) {
        PlanCommand options = command == null ? new PlanCommand(null, null) : command;
        PlanningSettings planning = settings.planning();
        Instant now = clock.instant();
        int horizon = options.horizonOrDefault();

        List<ServiceRequest> open = requests.findByStatusInOrderByPriorityWeightDescSlaDeadlineAsc(PLANNABLE);
        Map<Long, ServiceRequest> requestsById = new HashMap<>();
        List<PlanRequest> planRequests = new ArrayList<>();
        for (ServiceRequest r : open) {
            requestsById.put(r.getId(), r);
            Set<String> skills = r.getServiceType().getSkills().stream().map(Skill::getCode).collect(Collectors.toSet());
            planRequests.add(new PlanRequest(r.getId(), r.getCreatedAt(), r.getPriorityWeight(), r.getSlaDeadline(),
                    r.getPreferredFrom(), r.getPreferredTo(), new GeoPoint(r.getLatitude(), r.getLongitude()),
                    skills, Duration.ofMinutes(r.getServiceType().getDefaultDurationMin())));
        }

        Map<Long, List<Visit>> fixed = fixedVisits(now, horizon);
        List<Technician> all = technicians.findAll();
        Map<Long, String> names = users.findAllById(all.stream().map(Technician::getUserId).toList()).stream()
                .collect(Collectors.toMap(AppUser::getId, AppUser::getFullName));
        List<PlanTechnician> staff = new ArrayList<>();
        for (Technician t : all) {
            TechnicianAvailability profile = availability.load(t.getUserId());
            Map<DayOfWeek, WorkSchedule.Hours> days = new EnumMap<>(DayOfWeek.class);
            for (TechnicianAvailability.Day d : profile.workingDays()) {
                days.put(DayOfWeek.of(d.weekday()), new WorkSchedule.Hours(d.start(), d.end()));
            }
            List<TimeRange> absences = profile.absences().stream().map(a -> new TimeRange(a.start(), a.end())).toList();
            staff.add(new PlanTechnician(t.getUserId(), names.getOrDefault(t.getUserId(), "user " + t.getUserId()),
                    profile.active(), profile.skillCodes(),
                    new GeoPoint(profile.homeLatitude(), profile.homeLongitude()), new WorkSchedule(days), absences,
                    fixed.getOrDefault(t.getUserId(), List.of())));
        }

        Config config = new Config(now, planning.zone(), planning.travel(), horizon, STEP_MINUTES,
                options.strategyOrDefault());
        Plan plan = ConstructiveScheduler.plan(planRequests, staff, config);
        return new Computation(plan, requestsById, planning.zone(), config.strategy().name(),
                horizon, now);
    }

    /** Active visits of all technicians around the planning period, as the planner has to work around them. */
    private Map<Long, List<Visit>> fixedVisits(Instant now, int horizonDays) {
        List<Appointment> existing = appointments.findByStatusNotAndStartAtBetweenOrderByStartAt(
                AppointmentStatus.CANCELLED, now.minus(Duration.ofDays(1)), now.plus(Duration.ofDays(horizonDays + 2L)));
        Map<Long, ServiceRequest> locations = requests
                .findAllById(existing.stream().map(Appointment::getRequestId).toList()).stream()
                .collect(Collectors.toMap(ServiceRequest::getId, r -> r));
        Map<Long, List<Visit>> byTechnician = new HashMap<>();
        for (Appointment a : existing) {
            ServiceRequest r = locations.get(a.getRequestId());
            byTechnician.computeIfAbsent(a.getTechnicianId(), k -> new ArrayList<>())
                    .add(new Visit(a.getStartAt(), a.getEndAt(), new GeoPoint(r.getLatitude(), r.getLongitude())));
        }
        return byTechnician;
    }

    // ------------------------------------------------------------------ result

    private PlanDto toDto(Long runId, boolean applied, Computation c) {
        List<PlanDto.PlacementDto> placements = c.plan.placements().stream().map(p -> {
            ServiceRequest r = c.requestsById.get(p.requestId());
            return new PlanDto.PlacementDto(r.getId(), r.getServiceType().getName(), r.getCity(),
                    r.getPriorityWeight(), r.getSlaDeadline(), p.technicianId(), p.technicianName(), p.start(),
                    p.end(), p.travelMinutesBefore(), p.addedTravelMinutes(), p.slaMet(), p.inPreferredWindow(),
                    p.warnings(), p.explanation());
        }).toList();
        List<PlanDto.UnplacedDto> unplaced = c.plan.unplaced().stream().map(u -> {
            ServiceRequest r = c.requestsById.get(u.requestId());
            return new PlanDto.UnplacedDto(r.getId(), r.getServiceType().getName(), r.getCity(),
                    r.getPriorityWeight(), u.reason().name(), u.message());
        }).toList();
        return new PlanDto(runId, applied, c.now, c.strategyName, c.horizonDays, placements, unplaced,
                c.plan.metrics());
    }
}
