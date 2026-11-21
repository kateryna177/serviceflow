package lt.vu.serviceflow.workorders;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import lt.vu.serviceflow.common.BadRequestException;
import lt.vu.serviceflow.common.ConflictException;
import lt.vu.serviceflow.common.NotFoundException;
import lt.vu.serviceflow.requests.Actor;
import lt.vu.serviceflow.requests.RequestStatus;
import lt.vu.serviceflow.requests.RequestStatusHistory;
import lt.vu.serviceflow.requests.RequestStatusHistoryRepository;
import lt.vu.serviceflow.requests.ServiceRequest;
import lt.vu.serviceflow.requests.ServiceRequestRepository;
import lt.vu.serviceflow.scheduling.Appointment;
import lt.vu.serviceflow.scheduling.AppointmentRepository;
import lt.vu.serviceflow.scheduling.AppointmentStatus;
import lt.vu.serviceflow.scheduling.SettingsService;
import lt.vu.serviceflow.users.AppUser;
import lt.vu.serviceflow.users.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Work orders (requirement FR-11). An order is opened together with a visit, the technician starts and completes
 * it, and completing it writes the used spare parts off the stock. Starting and completing move the visit and the
 * request along in the same transaction, so the three statuses never disagree.
 */
@Service
public class WorkOrderService {

    private static final int MAX_SUMMARY_LENGTH = 2000;

    private final WorkOrderRepository workOrders;
    private final WorkOrderPartRepository workOrderParts;
    private final SparePartRepository spareParts;
    private final AppointmentRepository appointments;
    private final ServiceRequestRepository requests;
    private final RequestStatusHistoryRepository history;
    private final UserRepository users;
    private final SettingsService settings;
    private final Clock clock;

    public WorkOrderService(WorkOrderRepository workOrders, WorkOrderPartRepository workOrderParts,
                            SparePartRepository spareParts, AppointmentRepository appointments,
                            ServiceRequestRepository requests, RequestStatusHistoryRepository history,
                            UserRepository users, SettingsService settings, Clock clock) {
        this.workOrders = workOrders;
        this.workOrderParts = workOrderParts;
        this.spareParts = spareParts;
        this.appointments = appointments;
        this.requests = requests;
        this.history = history;
        this.users = users;
        this.settings = settings;
        this.clock = clock;
    }

    // ------------------------------------------------------------------ life of the order

    /** Called when a visit is created: the order is born NEW and is immediately assigned to that visit. */
    public WorkOrder open(Appointment visit) {
        WorkOrder order = new WorkOrder(visit.getId(), clock.instant());
        order.assign();
        return workOrders.save(order);
    }

    /** Called when a visit is cancelled or moved: its order is cancelled with it. A visit without an order is fine. */
    public void closeFor(Long appointmentId) {
        workOrders.findByAppointmentId(appointmentId).ifPresent(WorkOrder::cancel);
    }

    /** The order of a visit, for the request page. */
    @Transactional(readOnly = true)
    public Optional<WorkOrderDto> summaryFor(Long appointmentId) {
        return workOrders.findByAppointmentId(appointmentId).map(order -> new WorkOrderDto(
                order.getId(), order.getStatus(), order.getStartedAt(), order.getCompletedAt(),
                order.getWorkSummary(), partsByOrder(List.of(order.getId())).getOrDefault(order.getId(), List.of())));
    }

    // ------------------------------------------------------------------ the technician's day

    /** The technician's jobs of one day (default: today), plus any job left in progress on an earlier day. */
    @Transactional(readOnly = true)
    public List<MyVisitDto> myDay(Actor actor, LocalDate date) {
        ZoneId zone = settings.planning().zone();
        LocalDate day = date != null ? date : clock.instant().atZone(zone).toLocalDate();
        Instant from = day.atStartOfDay(zone).toInstant();
        Instant to = day.plusDays(1).atStartOfDay(zone).toInstant().minusMillis(1);

        List<Appointment> visits = new ArrayList<>(appointments
                .findByTechnicianIdAndStatusAndStartAtBeforeOrderByStartAt(
                        actor.userId(), AppointmentStatus.IN_PROGRESS, from));
        visits.addAll(appointments.findByTechnicianIdAndStatusNotAndStartAtBetweenOrderByStartAt(
                actor.userId(), AppointmentStatus.CANCELLED, from, to));
        if (visits.isEmpty()) {
            return List.of();
        }

        Map<Long, WorkOrder> orders = workOrders
                .findByAppointmentIdIn(visits.stream().map(Appointment::getId).toList()).stream()
                .collect(Collectors.toMap(WorkOrder::getAppointmentId, o -> o));
        Map<Long, ServiceRequest> requestsById = requests
                .findAllById(visits.stream().map(Appointment::getRequestId).toList()).stream()
                .collect(Collectors.toMap(ServiceRequest::getId, r -> r));
        Map<Long, AppUser> customers = users
                .findAllById(requestsById.values().stream().map(ServiceRequest::getCustomerId).distinct().toList())
                .stream().collect(Collectors.toMap(AppUser::getId, u -> u, (a, b) -> a));
        Map<Long, List<PartUsageDto>> parts = partsByOrder(orders.values().stream().map(WorkOrder::getId).toList());

        List<MyVisitDto> result = new ArrayList<>();
        for (Appointment visit : visits) {
            WorkOrder order = orders.get(visit.getId());
            ServiceRequest request = requestsById.get(visit.getRequestId());
            if (order == null || request == null) {
                continue;   // a visit without an order cannot be worked on from here
            }
            result.add(toVisit(order, visit, request, customers.get(request.getCustomerId()),
                    parts.getOrDefault(order.getId(), List.of())));
        }
        return result;
    }

    @Transactional
    public MyVisitDto start(Actor actor, Long workOrderId) {
        Owned owned = own(actor, workOrderId);
        WorkOrder order = owned.order();
        Appointment visit = owned.visit();
        if (order.getStatus() == WorkOrderStatus.ASSIGNED
                && appointments.existsByTechnicianIdAndStatus(actor.userId(), AppointmentStatus.IN_PROGRESS)) {
            // Constraint C4 also holds on site: one job at a time.
            throw new ConflictException("Finish the job that is in progress before starting another one");
        }
        ServiceRequest request = requestOf(visit);
        Instant now = clock.instant();

        order.start(now);
        visit.start();
        request.moveTo(RequestStatus.IN_PROGRESS, now);
        history.save(new RequestStatusHistory(request.getId(), RequestStatus.SCHEDULED, RequestStatus.IN_PROGRESS,
                actor.userId(), now, "Work started by " + userName(actor.userId())));

        return toVisit(order, visit, request, customerOf(request), List.of());
    }

    @Transactional
    public MyVisitDto complete(Actor actor, Long workOrderId, CompleteWorkRequest req) {
        String summary = req.workSummary() == null ? "" : req.workSummary().trim();
        if (summary.isEmpty()) {
            throw new BadRequestException("Describe the work that was done");
        }
        if (summary.length() > MAX_SUMMARY_LENGTH) {
            throw new BadRequestException("The description must not be longer than " + MAX_SUMMARY_LENGTH + " characters");
        }
        Owned owned = own(actor, workOrderId);
        WorkOrder order = owned.order();
        Appointment visit = owned.visit();
        ServiceRequest request = requestOf(visit);
        Instant now = clock.instant();

        // The status changes come first: they refuse an order that was never started or is already closed.
        order.complete(summary, now);
        visit.complete();
        request.moveTo(RequestStatus.COMPLETED, now);
        List<PartUsageDto> used = writeOffParts(order, req.parts());
        history.save(new RequestStatusHistory(request.getId(), RequestStatus.IN_PROGRESS, RequestStatus.COMPLETED,
                actor.userId(), now, "Work completed by " + userName(actor.userId())));

        return toVisit(order, visit, request, customerOf(request), used);
    }

    // ------------------------------------------------------------------ helpers

    /**
     * Takes the spare parts off the stock. Lines for the same part are added together first. Each write-off is one
     * atomic statement; if any part is short the whole completion is rolled back, so no stock is lost.
     */
    private List<PartUsageDto> writeOffParts(WorkOrder order, List<CompleteWorkRequest.PartLine> lines) {
        Map<Long, Integer> wanted = new LinkedHashMap<>();
        if (lines != null) {
            for (CompleteWorkRequest.PartLine line : lines) {
                if (line.quantity() <= 0) {
                    throw new BadRequestException("The quantity of a part must be positive");
                }
                wanted.merge(line.sparePartId(), line.quantity(), Integer::sum);
            }
        }
        List<PartUsageDto> used = new ArrayList<>();
        for (Map.Entry<Long, Integer> entry : wanted.entrySet()) {
            Long partId = entry.getKey();
            int quantity = entry.getValue();
            SparePart part = spareParts.findById(partId)
                    .orElseThrow(() -> new NotFoundException("Spare part " + partId + " not found"));
            if (spareParts.writeOff(partId, quantity) == 0) {
                throw new ConflictException("Not enough in stock: " + part.getName() + " (" + part.getSku()
                        + "), requested " + quantity);
            }
            workOrderParts.save(new WorkOrderPart(order.getId(), partId, quantity));
            used.add(new PartUsageDto(partId, part.getSku(), part.getName(), quantity));
        }
        return used;
    }

    private Map<Long, List<PartUsageDto>> partsByOrder(Collection<Long> orderIds) {
        if (orderIds.isEmpty()) {
            return Map.of();
        }
        List<WorkOrderPart> lines = workOrderParts.findByIdWorkOrderIdIn(orderIds);
        Map<Long, SparePart> catalog = spareParts
                .findAllById(lines.stream().map(l -> l.getId().getSparePartId()).distinct().toList()).stream()
                .collect(Collectors.toMap(SparePart::getId, p -> p));
        Map<Long, List<PartUsageDto>> result = new HashMap<>();
        for (WorkOrderPart line : lines) {
            SparePart part = catalog.get(line.getId().getSparePartId());
            if (part != null) {
                result.computeIfAbsent(line.getId().getWorkOrderId(), k -> new ArrayList<>())
                        .add(new PartUsageDto(part.getId(), part.getSku(), part.getName(), line.getQuantity()));
            }
        }
        return result;
    }

    /** A technician sees and changes only the orders of their own visits; a foreign order is reported as not found. */
    private Owned own(Actor actor, Long workOrderId) {
        WorkOrder order = workOrders.findById(workOrderId)
                .orElseThrow(() -> new NotFoundException("Work order " + workOrderId + " not found"));
        Appointment visit = appointments.findById(order.getAppointmentId())
                .filter(a -> a.getTechnicianId().equals(actor.userId()))
                .orElseThrow(() -> new NotFoundException("Work order " + workOrderId + " not found"));
        return new Owned(order, visit);
    }

    private ServiceRequest requestOf(Appointment visit) {
        return requests.findById(visit.getRequestId())
                .orElseThrow(() -> new NotFoundException("Request " + visit.getRequestId() + " not found"));
    }

    private AppUser customerOf(ServiceRequest request) {
        return users.findById(request.getCustomerId()).orElse(null);
    }

    private String userName(Long userId) {
        return users.findById(userId).map(AppUser::getFullName).orElse("user " + userId);
    }

    private static MyVisitDto toVisit(WorkOrder order, Appointment visit, ServiceRequest request, AppUser customer,
                                      List<PartUsageDto> parts) {
        return new MyVisitDto(order.getId(), request.getId(), request.getServiceType().getName(),
                customer == null ? null : customer.getFullName(), customer == null ? null : customer.getPhone(),
                request.getAddressLine(), request.getCity(), request.getLatitude(), request.getLongitude(),
                request.getDescription(), request.getUrgency(), request.getSlaDeadline(), visit.getStartAt(),
                visit.getEndAt(), visit.getTravelMinutesBefore(), order.getStatus(), order.getStartedAt(),
                order.getCompletedAt(), order.getWorkSummary(), parts);
    }

    private record Owned(WorkOrder order, Appointment visit) {
    }
}
