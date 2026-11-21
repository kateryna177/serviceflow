package lt.vu.serviceflow.scheduling;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import lt.vu.serviceflow.catalog.Skill;
import lt.vu.serviceflow.catalog.ServiceType;
import lt.vu.serviceflow.common.ConflictException;
import lt.vu.serviceflow.notifications.NotificationService;
import lt.vu.serviceflow.notifications.NotificationTexts.Cause;
import lt.vu.serviceflow.requests.Actor;
import lt.vu.serviceflow.requests.RequestService;
import lt.vu.serviceflow.requests.RequestStatus;
import lt.vu.serviceflow.requests.RequestStatusHistory;
import lt.vu.serviceflow.requests.RequestStatusHistoryRepository;
import lt.vu.serviceflow.requests.ServiceRequest;
import lt.vu.serviceflow.requests.ServiceRequestRepository;
import lt.vu.serviceflow.requests.Urgency;
import lt.vu.serviceflow.resources.TechnicianAvailability;
import lt.vu.serviceflow.resources.TechnicianAvailabilityService;
import lt.vu.serviceflow.scheduling.core.TravelModel;
import lt.vu.serviceflow.scheduling.core.Violation;
import lt.vu.serviceflow.users.UserRepository;
import lt.vu.serviceflow.workorders.WorkOrderService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * Service-level scenarios. The rules themselves are tested in FeasibilityCheckerTest; here we check that the
 * service saves only feasible assignments and keeps statuses and visits consistent.
 * Time: "now" is Monday 16 Nov 2026, 07:00 in Vilnius; the technician works Mon-Fri 08:00-17:00.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AssignmentServiceTest {

    private static final ZoneId ZONE = ZoneId.of("Europe/Vilnius");
    private static final Instant NOW = Instant.parse("2026-11-16T05:00:00Z");
    private static final Actor DISPATCHER = new Actor(9L, true);

    @Mock ServiceRequestRepository requests;
    @Mock RequestStatusHistoryRepository history;
    @Mock AppointmentRepository appointments;
    @Mock TechnicianAvailabilityService availability;
    @Mock SettingsService settings;
    @Mock UserRepository users;
    @Mock RequestService requestService;
    @Mock WorkOrderService workOrders;
    @Mock NotificationService notifications;

    private AssignmentService service() {
        when(settings.planning()).thenReturn(new PlanningSettings(new TravelModel(40, 1.3), ZONE));
        return new AssignmentService(requests, history, appointments, availability, settings, users,
                requestService, workOrders, notifications, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private static Instant at(int hour, int minute) {
        return LocalDateTime.of(2026, 11, 16, hour, minute).atZone(ZONE).toInstant();
    }

    /** A request that is not registered in the mocked repository. */
    private static ServiceRequest plainRequest(long id) {
        ServiceType type = new ServiceType();
        type.update("AC_REPAIR", "Air conditioner repair", null, 60, 4, 24, true,
                Set.of(new Skill("HVAC_BASIC", "Basic")));
        ServiceRequest r = new ServiceRequest(5L, type, null, null, "Tilzes 1", "Siauliai", 55.9349, 23.3137,
                null, null, Urgency.NORMAL, 4, NOW.plus(Duration.ofHours(24)), NOW);
        ReflectionTestUtils.setField(r, "id", id);
        return r;
    }

    /** Request number 1, in the given status, returned by the mocked repository. */
    private ServiceRequest request(RequestStatus status) {
        ServiceRequest r = plainRequest(1L);
        if (status == RequestStatus.SCHEDULED) {
            r.moveTo(RequestStatus.SCHEDULED, NOW);
        } else if (status == RequestStatus.CANCELLED) {
            r.cancel(null, NOW);
        }
        when(requests.findById(1L)).thenReturn(Optional.of(r));
        return r;
    }

    private void technician(Set<String> skills) {
        List<TechnicianAvailability.Day> days = List.of(1, 2, 3, 4, 5).stream()
                .map(d -> new TechnicianAvailability.Day(d, LocalTime.of(8, 0), LocalTime.of(17, 0)))
                .toList();
        when(availability.load(7L)).thenReturn(new TechnicianAvailability(7L, true, 55.9349, 23.3137,
                skills, days, List.of()));
    }

    private static Appointment visit(Instant start) {
        return new Appointment(1L, 7L, start, start.plus(Duration.ofMinutes(60)), 0,
                AppointmentStatus.CONFIRMED, true, "earlier");
    }

    // ---- assign

    @Test
    void assignSavesAConfirmedLockedVisitAndSchedulesTheRequest() {
        ServiceRequest request = request(RequestStatus.NEW);
        technician(Set.of("HVAC_BASIC"));

        service().assign(DISPATCHER, new AssignRequest(1L, 7L, at(10, 0)));

        ArgumentCaptor<Appointment> saved = ArgumentCaptor.forClass(Appointment.class);
        verify(appointments).save(saved.capture());
        assertThat(saved.getValue().getRequestId()).isEqualTo(1L);
        assertThat(saved.getValue().getTechnicianId()).isEqualTo(7L);
        assertThat(saved.getValue().getStartAt()).isEqualTo(at(10, 0));
        assertThat(saved.getValue().getEndAt()).isEqualTo(at(11, 0));
        assertThat(saved.getValue().getStatus()).isEqualTo(AppointmentStatus.CONFIRMED);
        assertThat(saved.getValue().isLocked()).isTrue();
        assertThat(request.getStatus()).isEqualTo(RequestStatus.SCHEDULED);

        ArgumentCaptor<RequestStatusHistory> change = ArgumentCaptor.forClass(RequestStatusHistory.class);
        verify(history).save(change.capture());
        assertThat(change.getValue().getFromStatus()).isEqualTo(RequestStatus.NEW);
        assertThat(change.getValue().getToStatus()).isEqualTo(RequestStatus.SCHEDULED);
        assertThat(change.getValue().getComment()).startsWith("Assigned to");
    }

    @Test
    void assignRejectsAnInfeasibleTimeAndSavesNothing() {
        ServiceRequest request = request(RequestStatus.NEW);
        technician(Set.of("HVAC_BASIC"));

        assertThatThrownBy(() -> service().assign(DISPATCHER, new AssignRequest(1L, 7L, at(7, 30))))
                .isInstanceOf(AssignmentRejectedException.class)
                .satisfies(e -> assertThat(((AssignmentRejectedException) e).getViolations())
                        .extracting(Violation::type)
                        .containsExactly(Violation.Type.OUTSIDE_WORKING_HOURS));

        verify(appointments, never()).save(any());
        verify(history, never()).save(any());
        assertThat(request.getStatus()).isEqualTo(RequestStatus.NEW);
    }

    @Test
    void assignRejectsATechnicianWithoutTheRequiredSkill() {
        request(RequestStatus.NEW);
        technician(Set.of("ELECTRICAL"));

        assertThatThrownBy(() -> service().assign(DISPATCHER, new AssignRequest(1L, 7L, at(10, 0))))
                .isInstanceOf(AssignmentRejectedException.class);
        verify(appointments, never()).save(any());
    }

    @Test
    void assignRejectsARequestThatCannotBeAssignedAnymore() {
        request(RequestStatus.CANCELLED);
        technician(Set.of("HVAC_BASIC"));

        assertThatThrownBy(() -> service().assign(DISPATCHER, new AssignRequest(1L, 7L, at(10, 0))))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void reassigningReleasesTheOldVisitAndMayReuseItsTime() {
        ServiceRequest request = request(RequestStatus.SCHEDULED);
        technician(Set.of("HVAC_BASIC"));
        Appointment old = visit(at(10, 0));
        ReflectionTestUtils.setField(old, "id", 100L);
        when(appointments.findByRequestIdAndStatusNot(1L, AppointmentStatus.CANCELLED)).thenReturn(Optional.of(old));
        // The old visit is still in the technician's calendar, but it belongs to this request and must not block it.
        when(appointments.findByTechnicianIdAndStatusNotAndStartAtBetweenOrderByStartAt(
                eq(7L), eq(AppointmentStatus.CANCELLED), any(), any())).thenReturn(List.of(old));

        service().assign(DISPATCHER, new AssignRequest(1L, 7L, at(10, 0)));

        assertThat(old.getStatus()).isEqualTo(AppointmentStatus.CANCELLED);
        verify(workOrders).closeFor(100L);          // the order of the released visit is cancelled with it
        assertThat(request.getStatus()).isEqualTo(RequestStatus.SCHEDULED);
        ArgumentCaptor<RequestStatusHistory> changes = ArgumentCaptor.forClass(RequestStatusHistory.class);
        verify(history, times(2)).save(changes.capture());
        assertThat(changes.getAllValues().get(0).getToStatus()).isEqualTo(RequestStatus.UNSCHEDULED);
        assertThat(changes.getAllValues().get(1).getFromStatus()).isEqualTo(RequestStatus.UNSCHEDULED);
        assertThat(changes.getAllValues().get(1).getToStatus()).isEqualTo(RequestStatus.SCHEDULED);
    }

    @Test
    void assignOpensAWorkOrderForTheNewVisit() {
        request(RequestStatus.NEW);
        technician(Set.of("HVAC_BASIC"));
        when(appointments.save(any(Appointment.class))).thenAnswer(inv -> inv.getArgument(0));

        service().assign(DISPATCHER, new AssignRequest(1L, 7L, at(10, 0)));

        ArgumentCaptor<Appointment> opened = ArgumentCaptor.forClass(Appointment.class);
        verify(workOrders).open(opened.capture());
        assertThat(opened.getValue().getStartAt()).isEqualTo(at(10, 0));
    }

    @Test
    void anInfeasibleAssignmentOpensNoWorkOrder() {
        request(RequestStatus.NEW);
        technician(Set.of("ELECTRICAL"));

        assertThatThrownBy(() -> service().assign(DISPATCHER, new AssignRequest(1L, 7L, at(10, 0))))
                .isInstanceOf(AssignmentRejectedException.class);
        verify(workOrders, never()).open(any());
    }

    // ---- unassign

    @Test
    void unassignReturnsTheRequestToTheQueue() {
        ServiceRequest request = request(RequestStatus.SCHEDULED);
        Appointment visit = visit(at(10, 0));
        ReflectionTestUtils.setField(visit, "id", 100L);
        when(appointments.findByRequestIdAndStatusNot(1L, AppointmentStatus.CANCELLED)).thenReturn(Optional.of(visit));

        service().unassign(DISPATCHER, 1L);

        assertThat(visit.getStatus()).isEqualTo(AppointmentStatus.CANCELLED);
        verify(workOrders).closeFor(100L);
        assertThat(request.getStatus()).isEqualTo(RequestStatus.UNSCHEDULED);
    }

    @Test
    void onlyAScheduledRequestCanBeUnassigned() {
        request(RequestStatus.NEW);

        assertThatThrownBy(() -> service().unassign(DISPATCHER, 1L)).isInstanceOf(ConflictException.class);
    }

    // ---- check and suggestions

    @Test
    void checkReportsViolationsWithoutChangingAnything() {
        ServiceRequest request = request(RequestStatus.NEW);
        technician(Set.of());

        AssignmentCheckDto result = service().check(new AssignRequest(1L, 7L, at(10, 0)));

        assertThat(result.feasible()).isFalse();
        assertThat(result.violations()).extracting(Violation::type).containsExactly(Violation.Type.MISSING_SKILL);
        verify(appointments, never()).save(any());
        assertThat(request.getStatus()).isEqualTo(RequestStatus.NEW);
    }

    @Test
    void suggestionsGiveTheEarliestFreeStartOnEachWorkingDay() {
        request(RequestStatus.NEW);
        technician(Set.of("HVAC_BASIC"));

        List<SuggestionDto> slots = service().suggestions(1L, 7L);

        assertThat(slots).hasSize(5);
        assertThat(slots.get(0).startAt()).isEqualTo(at(8, 0));                 // Monday, 08:00
        assertThat(slots).allSatisfy(s -> assertThat(s.startAt().atZone(ZONE).toLocalTime()).isEqualTo(LocalTime.of(8, 0)));
        assertThat(slots).extracting(s -> s.startAt().atZone(ZONE).getDayOfWeek().getValue())
                .containsExactly(1, 2, 3, 4, 5);                                 // the weekend is skipped
    }

    @Test
    void suggestionsSkipAnOccupiedStart() {
        request(RequestStatus.NEW);
        technician(Set.of("HVAC_BASIC"));
        // Another job of the same technician (a different request at the same place) from 08:00 to 09:00.
        Appointment busy = new Appointment(2L, 7L, at(8, 0), at(9, 0), 0, AppointmentStatus.CONFIRMED, true, "x");
        ServiceRequest other = plainRequest(2L);
        when(appointments.findByTechnicianIdAndStatusNotAndStartAtBetweenOrderByStartAt(
                eq(7L), eq(AppointmentStatus.CANCELLED), any(), any())).thenReturn(List.of(busy));
        when(requests.findAllById(any())).thenReturn(List.of(other));

        List<SuggestionDto> slots = service().suggestions(1L, 7L);

        assertThat(slots.get(0).startAt()).isEqualTo(at(9, 0));                 // first free start on Monday
    }

    // ---- notifications

    @Test
    void assignReportsTheNewVisitToTheNotificationService() {
        ServiceRequest request = request(RequestStatus.NEW);
        technician(Set.of("HVAC_BASIC"));

        service().assign(DISPATCHER, new AssignRequest(1L, 7L, at(10, 0)));

        verify(notifications).visitPlaced(eq(request), any(), isNull(), eq(9L));
    }

    @Test
    void reassigningReportsTheVisitItReplaces() {
        ServiceRequest request = request(RequestStatus.SCHEDULED);
        technician(Set.of("HVAC_BASIC"));
        Appointment old = visit(at(10, 0));
        ReflectionTestUtils.setField(old, "id", 100L);
        when(appointments.findByRequestIdAndStatusNot(1L, AppointmentStatus.CANCELLED)).thenReturn(Optional.of(old));
        when(appointments.findByTechnicianIdAndStatusNotAndStartAtBetweenOrderByStartAt(
                eq(7L), eq(AppointmentStatus.CANCELLED), any(), any())).thenReturn(List.of(old));

        service().assign(DISPATCHER, new AssignRequest(1L, 7L, at(11, 0)));

        verify(notifications).visitPlaced(eq(request), any(), eq(old), eq(9L));
    }

    @Test
    void aRejectedAssignmentSendsNoNotification() {
        request(RequestStatus.NEW);
        technician(Set.of("ELECTRICAL"));

        assertThatThrownBy(() -> service().assign(DISPATCHER, new AssignRequest(1L, 7L, at(10, 0))))
                .isInstanceOf(AssignmentRejectedException.class);

        verify(notifications, never()).visitPlaced(any(), any(), any(), any());
    }

    @Test
    void unassignReportsTheCancelledVisit() {
        ServiceRequest request = request(RequestStatus.SCHEDULED);
        Appointment visit = visit(at(10, 0));
        ReflectionTestUtils.setField(visit, "id", 100L);
        when(appointments.findByRequestIdAndStatusNot(1L, AppointmentStatus.CANCELLED)).thenReturn(Optional.of(visit));

        service().unassign(DISPATCHER, 1L);

        verify(notifications).visitCancelled(request, visit, Cause.UNASSIGNED, 9L);
    }
}
