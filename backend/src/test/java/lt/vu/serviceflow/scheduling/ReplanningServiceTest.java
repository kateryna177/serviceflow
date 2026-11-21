package lt.vu.serviceflow.scheduling;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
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
import lt.vu.serviceflow.requests.Actor;
import lt.vu.serviceflow.requests.RequestStatus;
import lt.vu.serviceflow.requests.RequestStatusHistory;
import lt.vu.serviceflow.requests.RequestStatusHistoryRepository;
import lt.vu.serviceflow.requests.ServiceRequest;
import lt.vu.serviceflow.requests.ServiceRequestRepository;
import lt.vu.serviceflow.requests.Urgency;
import lt.vu.serviceflow.scheduling.core.ConstructiveScheduler.Metrics;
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
 * What an absence of a technician does to the plan. "Now" is Monday 16 Nov 2026, 07:00 in Vilnius; the absence
 * covers Monday 08:00-13:00.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ReplanningServiceTest {

    private static final ZoneId ZONE = ZoneId.of("Europe/Vilnius");
    private static final Instant NOW = Instant.parse("2026-11-16T05:00:00Z");
    private static final Actor DISPATCHER = new Actor(9L, true);
    private static final Instant ABSENCE_FROM = at(8, 0);
    private static final Instant ABSENCE_TO = at(13, 0);

    @Mock AppointmentRepository appointments;
    @Mock ServiceRequestRepository requests;
    @Mock RequestStatusHistoryRepository history;
    @Mock WorkOrderService workOrders;
    @Mock PlanningService planning;

    private static Instant at(int hour, int minute) {
        return LocalDateTime.of(2026, 11, 16, hour, minute).atZone(ZONE).toInstant();
    }

    private ReplanningService service(List<Appointment> nearby) {
        when(appointments.findByTechnicianIdAndStatusNotAndStartAtBetweenOrderByStartAt(any(), any(), any(), any()))
                .thenReturn(nearby);
        when(planning.run(any(), any(), any())).thenReturn(new PlanDto(55L, true, NOW, "PRIORITY_SLA", 14, List.of(),
                List.of(), new Metrics(0, 0, 0, 0, 0, 0, 0, 0, 0)));
        return new ReplanningService(appointments, requests, history, workOrders, planning,
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private static Appointment visit(long id, long requestId, int fromHour, int toHour, boolean locked,
                                     AppointmentStatus status) {
        Appointment a = new Appointment(requestId, 7L, at(fromHour, 0), at(toHour, 0), 0, status, locked, "x");
        ReflectionTestUtils.setField(a, "id", id);
        return a;
    }

    private ServiceRequest scheduledRequest(long id) {
        ServiceRequest r = new ServiceRequest(5L, new ServiceType(), null, null, "Tilzes 1", "Siauliai", 55.9, 23.3,
                null, null, Urgency.NORMAL, 4, NOW.plus(Duration.ofHours(24)), NOW);
        ReflectionTestUtils.setField(r, "id", id);
        r.moveTo(RequestStatus.SCHEDULED, NOW);
        when(requests.findById(id)).thenReturn(Optional.of(r));
        return r;
    }

    @Test
    void anAutomaticVisitInsideTheAbsenceIsReleasedAndPlannedAgain() {
        Appointment automatic = visit(11L, 1L, 9, 10, false, AppointmentStatus.CONFIRMED);
        ServiceRequest request = scheduledRequest(1L);

        ReplanningService.ReplanReport report = service(List.of(automatic))
                .onAbsence(DISPATCHER, 7L, ABSENCE_FROM, ABSENCE_TO);

        assertThat(automatic.getStatus()).isEqualTo(AppointmentStatus.CANCELLED);
        assertThat(request.getStatus()).isEqualTo(RequestStatus.UNSCHEDULED);
        verify(workOrders).closeFor(11L);
        verify(appointments).flush();
        ArgumentCaptor<RequestStatusHistory> change = ArgumentCaptor.forClass(RequestStatusHistory.class);
        verify(history).save(change.capture());
        assertThat(change.getValue().getComment()).contains("absent");

        ArgumentCaptor<PlanCommand> command = ArgumentCaptor.forClass(PlanCommand.class);
        // the planner also learns where the request was before (the released visit)
        verify(planning).run(any(), command.capture(), eq(List.of(automatic)));
        assertThat(command.getValue().requestIds()).isEqualTo(Set.of(1L));
        assertThat(command.getValue().replanUnlockedOrDefault()).isFalse();
        assertThat(report.releasedRequestIds()).containsExactly(1L);
        assertThat(report.needsAttention()).isEmpty();
        assertThat(report.plan().runId()).isEqualTo(55L);
    }

    @Test
    void aManualVisitInsideTheAbsenceIsNotMovedButReported() {
        Appointment manual = visit(12L, 2L, 11, 12, true, AppointmentStatus.CONFIRMED);

        ReplanningService.ReplanReport report = service(List.of(manual))
                .onAbsence(DISPATCHER, 7L, ABSENCE_FROM, ABSENCE_TO);

        assertThat(manual.getStatus()).isEqualTo(AppointmentStatus.CONFIRMED);
        assertThat(report.releasedRequestIds()).isEmpty();
        assertThat(report.needsAttention()).hasSize(1);
        assertThat(report.needsAttention().get(0).requestId()).isEqualTo(2L);
        assertThat(report.plan()).isNull();
        verify(planning, never()).run(any(), any(), any());
        verify(workOrders, never()).closeFor(any());
    }

    @Test
    void visitsOutsideTheAbsenceOrAlreadyStartedAreLeftAlone() {
        Appointment after = visit(13L, 3L, 15, 16, false, AppointmentStatus.CONFIRMED);
        Appointment touching = visit(14L, 4L, 13, 14, false, AppointmentStatus.CONFIRMED);   // starts when the absence ends
        Appointment started = visit(15L, 5L, 9, 10, false, AppointmentStatus.IN_PROGRESS);

        ReplanningService.ReplanReport report = service(List.of(after, touching, started))
                .onAbsence(DISPATCHER, 7L, ABSENCE_FROM, ABSENCE_TO);

        assertThat(report.releasedRequestIds()).isEmpty();
        assertThat(report.needsAttention()).isEmpty();
        assertThat(after.getStatus()).isEqualTo(AppointmentStatus.CONFIRMED);
        assertThat(touching.getStatus()).isEqualTo(AppointmentStatus.CONFIRMED);
        assertThat(started.getStatus()).isEqualTo(AppointmentStatus.IN_PROGRESS);
        verify(planning, never()).run(any(), any(), any());
    }

    @Test
    void aVisitThatReachesIntoTheAbsenceFromBeforeIsAffected() {
        Appointment early = visit(16L, 6L, 7, 9, false, AppointmentStatus.CONFIRMED);   // 07:00-09:00 overlaps from 08:00
        ServiceRequest request = scheduledRequest(6L);

        ReplanningService.ReplanReport report = service(List.of(early))
                .onAbsence(DISPATCHER, 7L, ABSENCE_FROM, ABSENCE_TO);

        assertThat(report.releasedRequestIds()).containsExactly(6L);
        assertThat(request.getStatus()).isEqualTo(RequestStatus.UNSCHEDULED);
    }
}
