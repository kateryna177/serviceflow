package lt.vu.serviceflow.notifications;

import java.time.Clock;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lt.vu.serviceflow.common.NotFoundException;
import lt.vu.serviceflow.notifications.NotificationTexts.Cause;
import lt.vu.serviceflow.notifications.NotificationTexts.Text;
import lt.vu.serviceflow.notifications.NotificationTexts.VisitInfo;
import lt.vu.serviceflow.requests.ServiceRequest;
import lt.vu.serviceflow.scheduling.Appointment;
import lt.vu.serviceflow.scheduling.SettingsService;
import lt.vu.serviceflow.users.AppUser;
import lt.vu.serviceflow.users.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * In-app notifications about visits. The message is saved in the same transaction as the change it reports, so a
 * customer is never told about a visit that was rolled back, and a saved change is never left without its message.
 * Nobody is notified about their own action (a customer who cancels a request does not get a message about it).
 */
@Service
public class NotificationService {

    private final NotificationRepository notifications;
    private final UserRepository users;
    private final SettingsService settings;
    private final Clock clock;

    public NotificationService(NotificationRepository notifications, UserRepository users,
                               SettingsService settings, Clock clock) {
        this.notifications = notifications;
        this.users = users;
        this.settings = settings;
        this.clock = clock;
    }

    // ------------------------------------------------------------------ writing (called by other services)

    /**
     * A visit was planned (previous == null) or an existing visit was moved (previous != null).
     *
     * @param actorId the user who caused the change; this user gets no message
     */
    @Transactional
    public void visitPlaced(ServiceRequest request, Appointment visit, Appointment previous, Long actorId) {
        if (previous != null && sameSlot(previous, visit)) {
            return;   // planned again at the very same time and place: nothing changed for anybody
        }
        ZoneId zone = settings.planning().zone();
        Map<Long, String> names = names(request, visit, previous);
        VisitInfo now = info(request, visit, names);

        // For the technician the visit is new when there was none before, or when it used to belong to someone else.
        boolean newForTechnician = previous == null || !previous.getTechnicianId().equals(visit.getTechnicianId());
        Text forCustomer = previous == null
                ? NotificationTexts.customerScheduled(now, zone)
                : NotificationTexts.customerRescheduled(now, previous.getStartAt(), previous.getEndAt(), zone);
        Text forTechnician = newForTechnician
                ? NotificationTexts.technicianScheduled(now, zone)
                : NotificationTexts.technicianRescheduled(now, previous.getStartAt(), previous.getEndAt(), zone);

        send(request.getCustomerId(), actorId, previous == null
                ? NotificationType.VISIT_SCHEDULED : NotificationType.VISIT_RESCHEDULED, request.getId(), forCustomer);
        send(visit.getTechnicianId(), actorId, newForTechnician
                ? NotificationType.VISIT_SCHEDULED : NotificationType.VISIT_RESCHEDULED, request.getId(), forTechnician);

        if (previous != null && !previous.getTechnicianId().equals(visit.getTechnicianId())) {
            send(previous.getTechnicianId(), actorId, NotificationType.VISIT_CANCELLED, request.getId(),
                    NotificationTexts.technicianVisitTaken(info(request, previous, names), zone));
        }
    }

    /** A visit was cancelled and no new visit replaces it. */
    @Transactional
    public void visitCancelled(ServiceRequest request, Appointment visit, Cause cause, Long actorId) {
        ZoneId zone = settings.planning().zone();
        VisitInfo info = info(request, visit, names(request, visit, null));
        send(request.getCustomerId(), actorId, NotificationType.VISIT_CANCELLED, request.getId(),
                NotificationTexts.customerCancelled(info, cause, zone));
        send(visit.getTechnicianId(), actorId, NotificationType.VISIT_CANCELLED, request.getId(),
                NotificationTexts.technicianCancelled(info, cause, zone));
    }

    // ------------------------------------------------------------------ reading (the notification page)

    @Transactional(readOnly = true)
    public List<NotificationDto> mine(Long userId) {
        return notifications.findTop50ByUserIdOrderByCreatedAtDescIdDesc(userId).stream()
                .map(NotificationDto::from).toList();
    }

    @Transactional(readOnly = true)
    public long unreadCount(Long userId) {
        return notifications.countByUserIdAndReadAtIsNull(userId);
    }

    /** A user can open only their own messages; a foreign one is reported as not found. */
    @Transactional
    public NotificationDto markRead(Long userId, Long id) {
        Notification n = notifications.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new NotFoundException("Notification " + id + " not found"));
        n.markRead(clock.instant());
        return NotificationDto.from(n);
    }

    @Transactional
    public int markAllRead(Long userId) {
        return notifications.markAllRead(userId, clock.instant());
    }

    // ------------------------------------------------------------------ helpers

    private void send(Long recipientId, Long actorId, NotificationType type, Long requestId, Text text) {
        if (recipientId == null || recipientId.equals(actorId)) {
            return;
        }
        notifications.save(new Notification(recipientId, requestId, type, text.subject(), text.body(), clock.instant()));
    }

    private static boolean sameSlot(Appointment a, Appointment b) {
        return a.getTechnicianId().equals(b.getTechnicianId())
                && a.getStartAt().equals(b.getStartAt()) && a.getEndAt().equals(b.getEndAt());
    }

    private Map<Long, String> names(ServiceRequest request, Appointment visit, Appointment previous) {
        List<Long> ids = new java.util.ArrayList<>(List.of(request.getCustomerId(), visit.getTechnicianId()));
        if (previous != null) {
            ids.add(previous.getTechnicianId());
        }
        return users.findAllById(ids).stream()
                .collect(Collectors.toMap(AppUser::getId, AppUser::getFullName, (a, b) -> a));
    }

    private static VisitInfo info(ServiceRequest request, Appointment visit, Map<Long, String> names) {
        return new VisitInfo(request.getId(), request.getServiceType().getName(), request.getAddressLine(),
                request.getCity(), names.getOrDefault(request.getCustomerId(), "the customer"),
                names.getOrDefault(visit.getTechnicianId(), "the technician"), visit.getStartAt(), visit.getEndAt());
    }
}
