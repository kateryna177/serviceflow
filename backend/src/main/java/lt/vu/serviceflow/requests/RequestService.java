package lt.vu.serviceflow.requests;

import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import lt.vu.serviceflow.catalog.ServiceType;
import lt.vu.serviceflow.catalog.ServiceTypeRepository;
import lt.vu.serviceflow.common.BadRequestException;
import lt.vu.serviceflow.common.NotFoundException;
import lt.vu.serviceflow.customers.CustomerService;
import lt.vu.serviceflow.notifications.NotificationService;
import lt.vu.serviceflow.notifications.NotificationTexts.Cause;
import lt.vu.serviceflow.scheduling.Appointment;
import lt.vu.serviceflow.scheduling.AppointmentRepository;
import lt.vu.serviceflow.scheduling.AppointmentStatus;
import lt.vu.serviceflow.scheduling.AppointmentSummaryDto;
import lt.vu.serviceflow.users.AppUser;
import lt.vu.serviceflow.users.UserRepository;
import lt.vu.serviceflow.workorders.WorkOrderDto;
import lt.vu.serviceflow.workorders.WorkOrderService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RequestService {

    private final ServiceRequestRepository requests;
    private final RequestStatusHistoryRepository history;
    private final ServiceTypeRepository serviceTypes;
    private final CustomerService customers;
    private final UserRepository users;
    private final AppointmentRepository appointments;
    private final WorkOrderService workOrders;
    private final NotificationService notifications;
    private final Clock clock;

    public RequestService(ServiceRequestRepository requests, RequestStatusHistoryRepository history,
                          ServiceTypeRepository serviceTypes, CustomerService customers,
                          UserRepository users, AppointmentRepository appointments, WorkOrderService workOrders,
                          NotificationService notifications, Clock clock) {
        this.requests = requests;
        this.history = history;
        this.serviceTypes = serviceTypes;
        this.customers = customers;
        this.users = users;
        this.appointments = appointments;
        this.workOrders = workOrders;
        this.notifications = notifications;
        this.clock = clock;
    }

    @Transactional
    public ServiceRequestDto create(Actor actor, CreateRequestRequest req) {
        checkCoordinates(req.latitude(), req.longitude());
        Instant now = clock.instant();
        if (req.preferredFrom() != null && req.preferredTo() != null
                && !req.preferredTo().isAfter(req.preferredFrom())) {
            throw new BadRequestException("The preferred time window must end after it starts");
        }
        if (req.preferredTo() != null && !req.preferredTo().isAfter(now)) {
            throw new BadRequestException("The preferred time window must be in the future");
        }
        ServiceType serviceType = serviceTypes.findById(req.serviceTypeId())
                .orElseThrow(() -> new NotFoundException("Service " + req.serviceTypeId() + " not found"));
        if (!serviceType.isActive()) {
            throw new BadRequestException("This service is not available");
        }
        customers.ensureProfile(actor.userId());
        if (req.equipmentId() != null) {
            customers.requireOwnedEquipment(actor.userId(), req.equipmentId());
        }

        int weight = PriorityPolicy.weight(serviceType.getBasePriority(), req.urgency());
        Instant deadline = PriorityPolicy.slaDeadline(now, serviceType.getSlaHours(), req.urgency());
        ServiceRequest request = requests.save(new ServiceRequest(actor.userId(), serviceType, req.equipmentId(),
                blankToNull(req.description()), req.addressLine().trim(), req.city().trim(),
                req.latitude(), req.longitude(), req.preferredFrom(), req.preferredTo(),
                req.urgency(), weight, deadline, now));
        history.save(new RequestStatusHistory(request.getId(), null, RequestStatus.NEW,
                actor.userId(), now, "Request created"));
        return detail(request);
    }

    @Transactional(readOnly = true)
    public List<ServiceRequestDto> listMine(Actor actor) {
        return toDtos(requests.findByCustomerIdOrderByCreatedAtDesc(actor.userId()));
    }

    /** The dispatcher queue, optionally limited to some statuses. */
    @Transactional(readOnly = true)
    public List<ServiceRequestDto> listForStaff(Set<RequestStatus> statuses) {
        List<ServiceRequest> found = statuses == null || statuses.isEmpty()
                ? requests.findAllByOrderByPriorityWeightDescSlaDeadlineAsc()
                : requests.findByStatusInOrderByPriorityWeightDescSlaDeadlineAsc(statuses);
        return toDtos(found);
    }

    @Transactional(readOnly = true)
    public ServiceRequestDto get(Actor actor, Long id) {
        return detail(findVisible(actor, id));
    }

    @Transactional
    public ServiceRequestDto cancel(Actor actor, Long id, String reason) {
        ServiceRequest request = findVisible(actor, id);
        RequestStatus from = request.getStatus();
        Instant now = clock.instant();
        String cleanReason = blankToNull(reason);
        request.cancel(cleanReason, now); // throws if the life cycle does not allow cancelling
        // A cancelled request must not keep blocking the technician's time.
        appointments.findByRequestIdAndStatusNot(id, AppointmentStatus.CANCELLED).ifPresent(visit -> {
            visit.cancel();
            workOrders.closeFor(visit.getId());
            notifications.visitCancelled(request, visit, Cause.REQUEST_CANCELLED, actor.userId());
        });
        history.save(new RequestStatusHistory(id, from, RequestStatus.CANCELLED, actor.userId(), now,
                cleanReason == null ? "Cancelled" : cleanReason));
        return detail(request);
    }

    /** Customers see only their own requests; a foreign request is reported as not found. */
    private ServiceRequest findVisible(Actor actor, Long id) {
        return requests.findById(id)
                .filter(r -> actor.staff() || r.getCustomerId().equals(actor.userId()))
                .orElseThrow(() -> new NotFoundException("Request " + id + " not found"));
    }

    private ServiceRequestDto detail(ServiceRequest r) {
        List<StatusChangeDto> changes = history.findByRequestIdOrderByChangedAtAscIdAsc(r.getId()).stream()
                .map(StatusChangeDto::from).toList();
        AppointmentSummaryDto visit = null;
        WorkOrderDto work = null;
        Optional<Appointment> active = appointments.findByRequestIdAndStatusNot(r.getId(), AppointmentStatus.CANCELLED);
        if (active.isPresent()) {
            Appointment appointment = active.get();
            String technicianName = users.findById(appointment.getTechnicianId())
                    .map(AppUser::getFullName)
                    .orElse(null);
            visit = AppointmentSummaryDto.from(appointment, technicianName);
            work = workOrders.summaryFor(appointment.getId()).orElse(null);
        }
        return toDto(r, changes, namesOf(List.of(r)), visit, work);
    }

    private List<ServiceRequestDto> toDtos(List<ServiceRequest> found) {
        Map<Long, String> names = namesOf(found);
        return found.stream().map(r -> toDto(r, List.of(), names, null, null)).toList();
    }

    private Map<Long, String> namesOf(Collection<ServiceRequest> found) {
        Set<Long> ids = found.stream().map(ServiceRequest::getCustomerId).collect(Collectors.toSet());
        return users.findAllById(ids).stream().collect(Collectors.toMap(AppUser::getId, AppUser::getFullName));
    }

    private static ServiceRequestDto toDto(ServiceRequest r, List<StatusChangeDto> changes, Map<Long, String> names,
                                           AppointmentSummaryDto appointment, WorkOrderDto workOrder) {
        ServiceType st = r.getServiceType();
        return new ServiceRequestDto(r.getId(), r.getCustomerId(), names.get(r.getCustomerId()),
                st.getId(), st.getCode(), st.getName(), r.getEquipmentId(), r.getDescription(),
                r.getAddressLine(), r.getCity(), r.getLatitude(), r.getLongitude(),
                r.getPreferredFrom(), r.getPreferredTo(), r.getUrgency(), r.getPriorityWeight(),
                r.getSlaDeadline(), r.getStatus(), r.getCancelReason(), r.getCreatedAt(), changes, appointment, workOrder);
    }

    private static void checkCoordinates(double latitude, double longitude) {
        if (latitude < -90 || latitude > 90 || longitude < -180 || longitude > 180) {
            throw new BadRequestException("Coordinates are out of range");
        }
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
