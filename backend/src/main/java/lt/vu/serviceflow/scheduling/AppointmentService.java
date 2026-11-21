package lt.vu.serviceflow.scheduling;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lt.vu.serviceflow.requests.ServiceRequest;
import lt.vu.serviceflow.requests.ServiceRequestRepository;
import lt.vu.serviceflow.users.AppUser;
import lt.vu.serviceflow.users.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The schedule board: all visits of one calendar day (in the business time zone). */
@Service
public class AppointmentService {

    private final AppointmentRepository appointments;
    private final ServiceRequestRepository requests;
    private final UserRepository users;
    private final SettingsService settings;

    public AppointmentService(AppointmentRepository appointments, ServiceRequestRepository requests,
                              UserRepository users, SettingsService settings) {
        this.appointments = appointments;
        this.requests = requests;
        this.users = users;
        this.settings = settings;
    }

    @Transactional(readOnly = true)
    public List<AppointmentDto> listForDate(LocalDate date) {
        var zone = settings.planning().zone();
        Instant from = date.atStartOfDay(zone).toInstant();
        Instant to = date.plusDays(1).atStartOfDay(zone).toInstant().minusMillis(1);
        List<Appointment> day = appointments
                .findByStatusNotAndStartAtBetweenOrderByStartAt(AppointmentStatus.CANCELLED, from, to);

        Map<Long, ServiceRequest> requestsById = requests
                .findAllById(day.stream().map(Appointment::getRequestId).toList()).stream()
                .collect(Collectors.toMap(ServiceRequest::getId, r -> r));
        List<Long> userIds = new java.util.ArrayList<>();
        day.forEach(a -> userIds.add(a.getTechnicianId()));
        requestsById.values().forEach(r -> userIds.add(r.getCustomerId()));
        Map<Long, String> names = users.findAllById(userIds).stream()
                .collect(Collectors.toMap(AppUser::getId, AppUser::getFullName, (a, b) -> a));

        return day.stream().map(a -> {
            ServiceRequest r = requestsById.get(a.getRequestId());
            return new AppointmentDto(a.getId(), a.getRequestId(), r.getServiceType().getName(),
                    names.get(r.getCustomerId()), r.getAddressLine(), r.getCity(), a.getTechnicianId(),
                    names.get(a.getTechnicianId()), a.getStartAt(), a.getEndAt(), a.getTravelMinutesBefore(),
                    a.getStatus(), a.isLocked());
        }).toList();
    }
}
