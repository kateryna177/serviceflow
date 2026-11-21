package lt.vu.serviceflow.notifications;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import lt.vu.serviceflow.catalog.ServiceType;
import lt.vu.serviceflow.common.NotFoundException;
import lt.vu.serviceflow.notifications.NotificationTexts.Cause;
import lt.vu.serviceflow.requests.ServiceRequest;
import lt.vu.serviceflow.requests.Urgency;
import lt.vu.serviceflow.scheduling.Appointment;
import lt.vu.serviceflow.scheduling.AppointmentStatus;
import lt.vu.serviceflow.scheduling.PlanningSettings;
import lt.vu.serviceflow.scheduling.SettingsService;
import lt.vu.serviceflow.scheduling.core.TravelModel;
import lt.vu.serviceflow.users.AppUser;
import lt.vu.serviceflow.users.Role;
import lt.vu.serviceflow.users.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;

/** Customer 5, technician 7 (the visit), technician 8 (another one), dispatcher 9 (the actor). */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class NotificationServiceTest {

    private static final ZoneId ZONE = ZoneId.of("Europe/Vilnius");
    private static final Instant NOW = Instant.parse("2026-11-16T05:00:00Z");
    private static final Long CUSTOMER = 5L;
    private static final Long TOM = 7L;
    private static final Long EVE = 8L;
    private static final Long DISPATCHER = 9L;

    @Mock NotificationRepository repository;
    @Mock UserRepository users;
    @Mock SettingsService settings;

    private NotificationService service() {
        when(settings.planning()).thenReturn(new PlanningSettings(new TravelModel(40, 1.3), ZONE));
        when(users.findAllById(any())).thenReturn(List.of(user(CUSTOMER, "Jane Customer"), user(TOM, "Tom Technician"),
                user(EVE, "Eve Technician")));
        return new NotificationService(repository, users, settings, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private static AppUser user(Long id, String name) {
        AppUser u = new AppUser(name.toLowerCase().replace(' ', '.') + "@serviceflow.test", "x", name, null, Role.CUSTOMER);
        ReflectionTestUtils.setField(u, "id", id);
        return u;
    }

    private static Instant at(int hour, int minute) {
        return LocalDateTime.of(2026, 11, 16, hour, minute).atZone(ZONE).toInstant();
    }

    private static ServiceRequest request() {
        ServiceType type = new ServiceType();
        type.update("AC_REPAIR", "Air conditioner repair", null, 60, 4, 24, true, Set.of());
        ServiceRequest r = new ServiceRequest(CUSTOMER, type, null, null, "Tilzes 1", "Siauliai", 55.93, 23.31,
                null, null, Urgency.NORMAL, 4, NOW.plus(Duration.ofHours(24)), NOW);
        ReflectionTestUtils.setField(r, "id", 1L);
        return r;
    }

    private static Appointment visit(Long technicianId, int fromHour, int toHour) {
        return new Appointment(1L, technicianId, at(fromHour, 0), at(toHour, 0), 0, AppointmentStatus.CONFIRMED, false, "x");
    }

    private List<Notification> saved(int expected) {
        ArgumentCaptor<Notification> captor = ArgumentCaptor.forClass(Notification.class);
        verify(repository, times(expected)).save(captor.capture());
        return captor.getAllValues();
    }

    private static Notification to(List<Notification> list, Long userId) {
        return list.stream().filter(n -> n.getUserId().equals(userId)).findFirst().orElseThrow();
    }

    // ---- a new visit

    @Test
    void aNewVisitIsReportedToTheCustomerAndTheTechnician() {
        service().visitPlaced(request(), visit(TOM, 10, 11), null, DISPATCHER);

        List<Notification> list = saved(2);

        Notification forCustomer = to(list, CUSTOMER);
        assertThat(forCustomer.getType()).isEqualTo(NotificationType.VISIT_SCHEDULED);
        assertThat(forCustomer.getRequestId()).isEqualTo(1L);
        assertThat(forCustomer.getStatus()).isEqualTo(NotificationStatus.SENT);
        assertThat(forCustomer.getBody()).contains("Tom Technician", "10:00");
        assertThat(forCustomer.getReadAt()).isNull();
        Notification forTechnician = to(list, TOM);
        assertThat(forTechnician.getType()).isEqualTo(NotificationType.VISIT_SCHEDULED);
        assertThat(forTechnician.getBody()).contains("Jane Customer", "Tilzes 1");
    }

    @Test
    void theUserWhoCausedTheChangeIsNotNotified() {
        service().visitPlaced(request(), visit(TOM, 10, 11), null, CUSTOMER);

        List<Notification> list = saved(1);
        assertThat(list.get(0).getUserId()).isEqualTo(TOM);
    }

    // ---- a moved visit

    @Test
    void aVisitMovedToAnotherTimeIsReportedAsRescheduledToTheSameTechnician() {
        service().visitPlaced(request(), visit(TOM, 13, 14), visit(TOM, 10, 11), DISPATCHER);

        List<Notification> list = saved(2);
        assertThat(to(list, CUSTOMER).getType()).isEqualTo(NotificationType.VISIT_RESCHEDULED);
        assertThat(to(list, CUSTOMER).getBody()).contains("13:00", "before: Mon 16 Nov, 10:00");
        assertThat(to(list, TOM).getType()).isEqualTo(NotificationType.VISIT_RESCHEDULED);
    }

    @Test
    void aVisitGivenToAnotherTechnicianTellsTheOldOneItIsCancelled() {
        service().visitPlaced(request(), visit(EVE, 10, 11), visit(TOM, 10, 11), DISPATCHER);

        List<Notification> list = saved(3);
        assertThat(to(list, CUSTOMER).getType()).isEqualTo(NotificationType.VISIT_RESCHEDULED);
        assertThat(to(list, EVE).getType()).isEqualTo(NotificationType.VISIT_SCHEDULED);   // new for Eve
        assertThat(to(list, TOM).getType()).isEqualTo(NotificationType.VISIT_CANCELLED);
        assertThat(to(list, TOM).getBody()).contains("another technician");
    }

    @Test
    void aVisitPlannedAgainInTheSameSlotSendsNothing() {
        service().visitPlaced(request(), visit(TOM, 10, 11), visit(TOM, 10, 11), DISPATCHER);

        verify(repository, never()).save(any());
    }

    // ---- a cancelled visit

    @Test
    void aCancelledVisitIsReportedToBothAndTheCauseIsGiven() {
        service().visitCancelled(request(), visit(TOM, 10, 11), Cause.TECHNICIAN_ABSENT, DISPATCHER);

        List<Notification> list = saved(2);
        assertThat(to(list, CUSTOMER).getType()).isEqualTo(NotificationType.VISIT_CANCELLED);
        assertThat(to(list, CUSTOMER).getBody()).contains("technician is absent", "new time");
        assertThat(to(list, TOM).getBody()).contains("technician is absent");
    }

    @Test
    void aCustomerWhoCancelsTheirOwnRequestOnlyTellsTheTechnician() {
        service().visitCancelled(request(), visit(TOM, 10, 11), Cause.REQUEST_CANCELLED, CUSTOMER);

        List<Notification> list = saved(1);
        assertThat(list.get(0).getUserId()).isEqualTo(TOM);
    }

    // ---- reading

    @Test
    void aUserCanMarkOnlyTheirOwnMessageAsRead() {
        Notification own = new Notification(CUSTOMER, 1L, NotificationType.VISIT_SCHEDULED, "s", "b", NOW);
        when(repository.findByIdAndUserId(11L, CUSTOMER)).thenReturn(Optional.of(own));

        NotificationDto dto = service().markRead(CUSTOMER, 11L);

        assertThat(dto.readAt()).isEqualTo(NOW);
        assertThatThrownBy(() -> service().markRead(CUSTOMER, 12L)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void markingAMessageReadTwiceKeepsTheFirstTime() {
        Notification n = new Notification(CUSTOMER, 1L, NotificationType.VISIT_SCHEDULED, "s", "b", NOW);
        n.markRead(NOW.plusSeconds(60));
        n.markRead(NOW.plusSeconds(120));

        assertThat(n.getReadAt()).isEqualTo(NOW.plusSeconds(60));
    }

    @Test
    void theUnreadCounterAndMarkAllUseTheRepository() {
        when(repository.countByUserIdAndReadAtIsNull(CUSTOMER)).thenReturn(3L);
        when(repository.markAllRead(CUSTOMER, NOW)).thenReturn(3);

        assertThat(service().unreadCount(CUSTOMER)).isEqualTo(3);
        assertThat(service().markAllRead(CUSTOMER)).isEqualTo(3);
    }
}
