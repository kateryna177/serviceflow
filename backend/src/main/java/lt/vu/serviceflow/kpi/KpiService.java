package lt.vu.serviceflow.kpi;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lt.vu.serviceflow.common.BadRequestException;
import lt.vu.serviceflow.kpi.KpiCalculator.CompletedRequest;
import lt.vu.serviceflow.kpi.KpiCalculator.Kpi;
import lt.vu.serviceflow.kpi.KpiCalculator.OpenRequest;
import lt.vu.serviceflow.kpi.KpiCalculator.PlannedVisit;
import lt.vu.serviceflow.kpi.KpiCalculator.TechnicianFact;
import lt.vu.serviceflow.requests.RequestStatus;
import lt.vu.serviceflow.requests.ServiceRequest;
import lt.vu.serviceflow.requests.ServiceRequestRepository;
import lt.vu.serviceflow.resources.Technician;
import lt.vu.serviceflow.resources.TechnicianAvailability;
import lt.vu.serviceflow.resources.TechnicianAvailabilityService;
import lt.vu.serviceflow.resources.TechnicianRepository;
import lt.vu.serviceflow.scheduling.Appointment;
import lt.vu.serviceflow.scheduling.AppointmentRepository;
import lt.vu.serviceflow.scheduling.AppointmentStatus;
import lt.vu.serviceflow.scheduling.SettingsService;
import lt.vu.serviceflow.scheduling.core.TimeRange;
import lt.vu.serviceflow.scheduling.core.WorkSchedule;
import lt.vu.serviceflow.users.AppUser;
import lt.vu.serviceflow.users.UserRepository;
import lt.vu.serviceflow.workorders.WorkOrder;
import lt.vu.serviceflow.workorders.WorkOrderRepository;
import lt.vu.serviceflow.workorders.WorkOrderStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Gathers the facts for the KPI page and lets {@link KpiCalculator} do the arithmetic. */
@Service
public class KpiService {

    static final int DEFAULT_DAYS_AROUND_TODAY = 7;
    static final int MAX_DAYS = 366;

    private final ServiceRequestRepository requests;
    private final AppointmentRepository appointments;
    private final WorkOrderRepository workOrders;
    private final TechnicianRepository technicians;
    private final TechnicianAvailabilityService availability;
    private final UserRepository users;
    private final SettingsService settings;
    private final Clock clock;

    public KpiService(ServiceRequestRepository requests, AppointmentRepository appointments,
                      WorkOrderRepository workOrders, TechnicianRepository technicians,
                      TechnicianAvailabilityService availability, UserRepository users, SettingsService settings,
                      Clock clock) {
        this.requests = requests;
        this.appointments = appointments;
        this.workOrders = workOrders;
        this.technicians = technicians;
        this.availability = availability;
        this.users = users;
        this.settings = settings;
        this.clock = clock;
    }

    /** KPIs for the days from..to (both included). Without dates: 7 days back and 7 days ahead of today. */
    @Transactional(readOnly = true)
    public Kpi kpi(LocalDate from, LocalDate to) {
        ZoneId zone = settings.planning().zone();
        Instant now = clock.instant();
        LocalDate today = now.atZone(zone).toLocalDate();
        LocalDate first = from != null ? from : today.minusDays(DEFAULT_DAYS_AROUND_TODAY);
        LocalDate last = to != null ? to : today.plusDays(DEFAULT_DAYS_AROUND_TODAY);
        if (last.isBefore(first)) {
            throw new BadRequestException("The end date must not be before the start date");
        }
        if (ChronoUnit.DAYS.between(first, last) >= MAX_DAYS) {
            throw new BadRequestException("The period must not be longer than " + MAX_DAYS + " days");
        }
        Instant start = first.atStartOfDay(zone).toInstant();
        Instant endExclusive = last.plusDays(1).atStartOfDay(zone).toInstant();
        Instant end = endExclusive.minusMillis(1);   // the repository queries include both ends

        List<RequestStatus> created = requests.findByCreatedAtBetween(start, end).stream()
                .map(ServiceRequest::getStatus).toList();

        List<OpenRequest> open = requests
                .findByStatusInOrderByPriorityWeightDescSlaDeadlineAsc(EnumSet.of(RequestStatus.NEW, RequestStatus.UNSCHEDULED))
                .stream().map(r -> new OpenRequest(r.getSlaDeadline())).toList();

        List<CompletedRequest> completed = completedIn(start, end);

        List<Appointment> visits = appointments.findByStatusNotAndStartAtBetweenOrderByStartAt(
                AppointmentStatus.CANCELLED, start, end);
        Map<Long, ServiceRequest> byId = requests.findAllById(visits.stream().map(Appointment::getRequestId).toList())
                .stream().collect(Collectors.toMap(ServiceRequest::getId, r -> r));
        List<PlannedVisit> planned = new ArrayList<>();
        for (Appointment a : visits) {
            ServiceRequest r = byId.get(a.getRequestId());
            if (r != null) {
                planned.add(new PlannedVisit(a.getTechnicianId(), a.getStartAt(), a.getEndAt(),
                        a.getTravelMinutesBefore(), r.getCreatedAt(), r.getSlaDeadline(),
                        a.getStatus() == AppointmentStatus.DONE));
            }
        }

        return KpiCalculator.calculate(new KpiCalculator.Input(first, last, zone, now, created, completed, open,
                planned, technicianFacts()));
    }

    private List<CompletedRequest> completedIn(Instant start, Instant end) {
        List<WorkOrder> orders = workOrders.findByStatusAndCompletedAtBetween(WorkOrderStatus.COMPLETED, start, end);
        if (orders.isEmpty()) {
            return List.of();
        }
        Map<Long, Appointment> visits = appointments
                .findAllById(orders.stream().map(WorkOrder::getAppointmentId).toList()).stream()
                .collect(Collectors.toMap(Appointment::getId, a -> a));
        Map<Long, ServiceRequest> byId = requests
                .findAllById(visits.values().stream().map(Appointment::getRequestId).toList()).stream()
                .collect(Collectors.toMap(ServiceRequest::getId, r -> r));
        List<CompletedRequest> result = new ArrayList<>();
        for (WorkOrder o : orders) {
            Appointment visit = visits.get(o.getAppointmentId());
            ServiceRequest r = visit == null ? null : byId.get(visit.getRequestId());
            if (r != null && o.getCompletedAt() != null) {
                result.add(new CompletedRequest(o.getCompletedAt(), r.getSlaDeadline()));
            }
        }
        return result;
    }

    private List<TechnicianFact> technicianFacts() {
        List<Technician> all = technicians.findAll();
        Map<Long, String> names = users.findAllById(all.stream().map(Technician::getUserId).toList()).stream()
                .collect(Collectors.toMap(AppUser::getId, AppUser::getFullName, (a, b) -> a));
        List<TechnicianFact> facts = new ArrayList<>();
        for (Technician t : all) {
            TechnicianAvailability profile = availability.load(t.getUserId());
            Map<DayOfWeek, WorkSchedule.Hours> days = new EnumMap<>(DayOfWeek.class);
            for (TechnicianAvailability.Day d : profile.workingDays()) {
                days.put(DayOfWeek.of(d.weekday()), new WorkSchedule.Hours(d.start(), d.end()));
            }
            List<TimeRange> absences = profile.absences().stream().map(a -> new TimeRange(a.start(), a.end())).toList();
            facts.add(new TechnicianFact(t.getUserId(), names.getOrDefault(t.getUserId(), "user " + t.getUserId()),
                    profile.active(), new WorkSchedule(days), absences));
        }
        return facts;
    }
}
