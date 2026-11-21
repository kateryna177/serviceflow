package lt.vu.serviceflow.scheduling;

import static org.assertj.core.api.Assertions.assertThat;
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
import java.util.Set;
import lt.vu.serviceflow.catalog.ServiceType;
import lt.vu.serviceflow.catalog.Skill;
import lt.vu.serviceflow.notifications.NotificationService;
import lt.vu.serviceflow.notifications.NotificationTexts.Cause;
import lt.vu.serviceflow.requests.Actor;
import lt.vu.serviceflow.requests.RequestStatus;
import lt.vu.serviceflow.requests.RequestStatusHistory;
import lt.vu.serviceflow.requests.RequestStatusHistoryRepository;
import lt.vu.serviceflow.requests.ServiceRequest;
import lt.vu.serviceflow.requests.ServiceRequestRepository;
import lt.vu.serviceflow.requests.Urgency;
import lt.vu.serviceflow.resources.Technician;
import lt.vu.serviceflow.resources.TechnicianAvailability;
import lt.vu.serviceflow.resources.TechnicianAvailabilityService;
import lt.vu.serviceflow.resources.TechnicianRepository;
import lt.vu.serviceflow.scheduling.core.TravelModel;
import lt.vu.serviceflow.users.AppUser;
import lt.vu.serviceflow.users.Role;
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
 * Service-level scenarios of automatic planning. The heuristic itself is tested in ConstructiveSchedulerTest; here
 * we check what the service saves and that a preview saves nothing.
 * Time: "now" is Monday 16 Nov 2026, 07:00 in Vilnius; the only technician works Mon-Fri 08:00-17:00.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PlanningServiceTest {

    private static final ZoneId ZONE = ZoneId.of("Europe/Vilnius");
    private static final Instant NOW = Instant.parse("2026-11-16T05:00:00Z");
    private static final Actor DISPATCHER = new Actor(9L, true);

    @Mock ServiceRequestRepository requests;
    @Mock RequestStatusHistoryRepository history;
    @Mock AppointmentRepository appointments;
    @Mock ScheduleRunRepository runs;
    @Mock TechnicianRepository technicians;
    @Mock TechnicianAvailabilityService availability;
    @Mock SettingsService settings;
    @Mock UserRepository users;
    @Mock WorkOrderService workOrders;
    @Mock NotificationService notifications;

    private PlanningService service() {
        when(settings.planning()).thenReturn(new PlanningSettings(new TravelModel(40, 1.3), ZONE));
        when(appointments.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
        when(runs.save(any())).thenAnswer(call -> {
            ScheduleRun run = call.getArgument(0);
            if (run.getId() == null) {
                ReflectionTestUtils.setField(run, "id", 55L);
            }
            return run;
        });
        when(appointments.findByStatusNotAndStartAtBetweenOrderByStartAt(any(), any(), any())).thenReturn(List.of());
        when(requests.findAllById(any())).thenReturn(List.of());
        return new PlanningService(requests, history, appointments, runs, technicians, availability, settings,
                users, workOrders, notifications, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private static Instant at(int hour, int minute) {
        return LocalDateTime.of(2026, 11, 16, hour, minute).atZone(ZONE).toInstant();
    }

    private static ServiceRequest openRequest(long id, RequestStatus status) {
        ServiceType type = new ServiceType();
        type.update("AC_REPAIR", "Air conditioner repair", null, 60, 4, 24, true,
                Set.of(new Skill("HVAC_BASIC", "Basic")));
        ServiceRequest r = new ServiceRequest(5L, type, null, null, "Tilzes 1", "Siauliai", 55.9349, 23.3137,
                null, null, Urgency.NORMAL, 4, NOW.plus(Duration.ofHours(24)), NOW);
        ReflectionTestUtils.setField(r, "id", id);
        if (status == RequestStatus.UNSCHEDULED) {
            r.moveTo(RequestStatus.UNSCHEDULED, NOW);
        }
        return r;
    }

    /** One technician (id 7) at the same point as the requests, working Mon-Fri 08:00-17:00. */
    private void technician(Set<String> skills) {
        when(technicians.findAll()).thenReturn(List.of(new Technician(7L, 55.9349, 23.3137)));
        AppUser user = new AppUser("tech@serviceflow.test", "x", "Tom Technician", null, Role.TECHNICIAN);
        ReflectionTestUtils.setField(user, "id", 7L);
        when(users.findAllById(any())).thenReturn(List.of(user));
        List<TechnicianAvailability.Day> days = List.of(1, 2, 3, 4, 5).stream()
                .map(d -> new TechnicianAvailability.Day(d, LocalTime.of(8, 0), LocalTime.of(17, 0)))
                .toList();
        when(availability.load(7L)).thenReturn(new TechnicianAvailability(7L, true, 55.9349, 23.3137,
                skills, days, List.of()));
    }

    private void openRequests(ServiceRequest... list) {
        when(requests.findByStatusInOrderByPriorityWeightDescSlaDeadlineAsc(any())).thenReturn(List.of(list));
    }

    @Test
    void previewShowsThePlanAndSavesNothing() {
        technician(Set.of("HVAC_BASIC"));
        ServiceRequest request = openRequest(1L, RequestStatus.NEW);
        openRequests(request);

        PlanDto plan = service().preview(null);

        assertThat(plan.applied()).isFalse();
        assertThat(plan.runId()).isNull();
        assertThat(plan.placements()).hasSize(1);
        assertThat(plan.placements().get(0).technicianName()).isEqualTo("Tom Technician");
        assertThat(plan.placements().get(0).startAt()).isEqualTo(at(8, 0));
        verify(appointments, never()).saveAndFlush(any());
        verify(runs, never()).save(any());
        verify(history, never()).save(any());
        verify(workOrders, never()).open(any());
        verify(notifications, never()).visitPlaced(any(), any(), any(), any());
        assertThat(request.getStatus()).isEqualTo(RequestStatus.NEW);
    }

    @Test
    void runSavesAnUnlockedConfirmedVisitOpensAWorkOrderAndSchedulesTheRequest() {
        technician(Set.of("HVAC_BASIC"));
        ServiceRequest request = openRequest(1L, RequestStatus.NEW);
        openRequests(request);

        PlanDto plan = service().run(DISPATCHER, null);

        assertThat(plan.applied()).isTrue();
        assertThat(plan.runId()).isEqualTo(55L);
        ArgumentCaptor<Appointment> saved = ArgumentCaptor.forClass(Appointment.class);
        verify(appointments).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getRequestId()).isEqualTo(1L);
        assertThat(saved.getValue().getTechnicianId()).isEqualTo(7L);
        assertThat(saved.getValue().getStartAt()).isEqualTo(at(8, 0));
        assertThat(saved.getValue().getEndAt()).isEqualTo(at(9, 0));
        assertThat(saved.getValue().getStatus()).isEqualTo(AppointmentStatus.CONFIRMED);
        assertThat(saved.getValue().isLocked()).isFalse();
        assertThat(saved.getValue().getScheduleRunId()).isEqualTo(55L);
        assertThat(saved.getValue().getExplanation()).contains("Automatic plan #55").contains("Tom Technician");
        verify(workOrders).open(saved.getValue());
        assertThat(request.getStatus()).isEqualTo(RequestStatus.SCHEDULED);

        ArgumentCaptor<RequestStatusHistory> change = ArgumentCaptor.forClass(RequestStatusHistory.class);
        verify(history).save(change.capture());
        assertThat(change.getValue().getFromStatus()).isEqualTo(RequestStatus.NEW);
        assertThat(change.getValue().getToStatus()).isEqualTo(RequestStatus.SCHEDULED);
        assertThat(change.getValue().getComment()).startsWith("Planned automatically (run #55)");
    }

    @Test
    void aRequestThatCannotBePlannedBecomesUnscheduledWithTheReason() {
        technician(Set.of("ELECTRICAL"));   // lacks HVAC_BASIC
        ServiceRequest request = openRequest(1L, RequestStatus.NEW);
        openRequests(request);

        PlanDto plan = service().run(DISPATCHER, null);

        assertThat(plan.placements()).isEmpty();
        assertThat(plan.unplaced()).hasSize(1);
        assertThat(plan.unplaced().get(0).reason()).isEqualTo("NO_QUALIFIED_TECHNICIAN");
        verify(appointments, never()).saveAndFlush(any());
        assertThat(request.getStatus()).isEqualTo(RequestStatus.UNSCHEDULED);
        ArgumentCaptor<RequestStatusHistory> change = ArgumentCaptor.forClass(RequestStatusHistory.class);
        verify(history).save(change.capture());
        assertThat(change.getValue().getToStatus()).isEqualTo(RequestStatus.UNSCHEDULED);
        assertThat(change.getValue().getComment()).contains("HVAC_BASIC");
    }

    @Test
    void anAlreadyUnscheduledRequestThatStillCannotBePlannedGetsNoNewHistoryEntry() {
        technician(Set.of("ELECTRICAL"));
        ServiceRequest request = openRequest(1L, RequestStatus.UNSCHEDULED);
        openRequests(request);

        service().run(DISPATCHER, null);

        assertThat(request.getStatus()).isEqualTo(RequestStatus.UNSCHEDULED);
        verify(history, never()).save(any());
    }

    @Test
    void existingVisitsAreRespected() {
        PlanningService service = service();   // sets the empty defaults first; this test then overrides two of them
        technician(Set.of("HVAC_BASIC"));
        ServiceRequest request = openRequest(1L, RequestStatus.NEW);
        openRequests(request);
        ServiceRequest other = openRequest(99L, RequestStatus.NEW);
        Appointment fixed = new Appointment(99L, 7L, at(8, 0), at(12, 0), 0, AppointmentStatus.CONFIRMED, true, "manual");
        when(appointments.findByStatusNotAndStartAtBetweenOrderByStartAt(any(), any(), any())).thenReturn(List.of(fixed));
        when(requests.findAllById(any())).thenReturn(List.of(other));

        PlanDto plan = service.preview(null);

        assertThat(plan.placements()).hasSize(1);
        assertThat(plan.placements().get(0).startAt()).isEqualTo(at(12, 0));
    }

    @Test
    void severalRequestsAreAllSavedInOneRunWithDifferentTimes() {
        technician(Set.of("HVAC_BASIC"));
        openRequests(openRequest(1L, RequestStatus.NEW), openRequest(2L, RequestStatus.UNSCHEDULED));

        PlanDto plan = service().run(DISPATCHER, null);

        assertThat(plan.placements()).hasSize(2);
        verify(appointments, times(2)).saveAndFlush(any());
        verify(workOrders, times(2)).open(any());
        assertThat(plan.metrics().placed()).isEqualTo(2);
        assertThat(plan.placements().get(0).startAt()).isEqualTo(at(8, 0));
        assertThat(plan.placements().get(1).startAt()).isEqualTo(at(9, 0));
    }

    @Test
    void anEmptyQueueGivesAnEmptyPlanAndStillRecordsTheRun() {
        technician(Set.of("HVAC_BASIC"));
        openRequests();

        PlanDto plan = service().run(DISPATCHER, null);

        assertThat(plan.placements()).isEmpty();
        assertThat(plan.unplaced()).isEmpty();
        assertThat(plan.metrics().requests()).isEqualTo(0);
        assertThat(plan.runId()).isEqualTo(55L);
    }

    private static ServiceRequest scheduledRequest(long id) {
        ServiceRequest r = openRequest(id, RequestStatus.NEW);
        r.moveTo(RequestStatus.SCHEDULED, NOW);
        return r;
    }

    private static Appointment visit(long id, long requestId, int fromHour, int toHour, boolean locked) {
        Appointment a = new Appointment(requestId, 7L, at(fromHour, 0), at(toHour, 0), 0, AppointmentStatus.CONFIRMED,
                locked, locked ? "manual" : "automatic");
        ReflectionTestUtils.setField(a, "id", id);
        return a;
    }

    @Test
    void replanningReleasesTheAutomaticVisitAndKeepsTheManualOne() {
        PlanningService service = service();
        technician(Set.of("HVAC_BASIC"));
        openRequests();   // nothing new is waiting
        Appointment automatic = visit(11L, 1L, 10, 12, false);
        Appointment manual = visit(12L, 2L, 8, 10, true);
        when(appointments.findByStatusNotAndStartAtBetweenOrderByStartAt(any(), any(), any()))
                .thenReturn(List.of(manual, automatic));
        ServiceRequest first = scheduledRequest(1L);
        ServiceRequest second = scheduledRequest(2L);
        when(requests.findAllById(any())).thenReturn(List.of(first, second));

        PlanDto plan = service.run(DISPATCHER, new PlanCommand(null, null, true, null));

        assertThat(automatic.getStatus()).isEqualTo(AppointmentStatus.CANCELLED);
        assertThat(manual.getStatus()).isEqualTo(AppointmentStatus.CONFIRMED);
        verify(workOrders).closeFor(11L);
        verify(workOrders, never()).closeFor(12L);
        verify(appointments).flush();
        assertThat(plan.placements()).hasSize(1);
        assertThat(plan.placements().get(0).requestId()).isEqualTo(1L);
        assertThat(plan.placements().get(0).startAt()).isEqualTo(at(10, 0));   // the manual visit holds 08:00-10:00
        assertThat(plan.placements().get(0).previousStartAt()).isEqualTo(at(10, 0));
        assertThat(plan.placements().get(0).previousTechnicianName()).isEqualTo("Tom Technician");
        assertThat(first.getStatus()).isEqualTo(RequestStatus.SCHEDULED);
        ArgumentCaptor<RequestStatusHistory> change = ArgumentCaptor.forClass(RequestStatusHistory.class);
        verify(history).save(change.capture());
        assertThat(change.getValue().getFromStatus()).isEqualTo(RequestStatus.SCHEDULED);
        assertThat(change.getValue().getToStatus()).isEqualTo(RequestStatus.SCHEDULED);
        assertThat(change.getValue().getComment()).startsWith("Planned again (run #55)");
    }

    @Test
    void withoutTheReplanOptionExistingAutomaticVisitsStayWhereTheyAre() {
        PlanningService service = service();
        technician(Set.of("HVAC_BASIC"));
        openRequests();
        Appointment automatic = visit(11L, 1L, 8, 10, false);
        when(appointments.findByStatusNotAndStartAtBetweenOrderByStartAt(any(), any(), any()))
                .thenReturn(List.of(automatic));
        when(requests.findAllById(any())).thenReturn(List.of(scheduledRequest(1L)));

        PlanDto plan = service.run(DISPATCHER, null);

        assertThat(plan.placements()).isEmpty();
        assertThat(automatic.getStatus()).isEqualTo(AppointmentStatus.CONFIRMED);
        verify(appointments, never()).flush();
        verify(workOrders, never()).closeFor(any());
    }

    @Test
    void aReleasedRequestThatCannotBePlacedAgainBecomesUnscheduled() {
        PlanningService service = service();
        technician(Set.of("ELECTRICAL"));   // nobody can do the job any more
        openRequests();
        Appointment automatic = visit(11L, 1L, 10, 12, false);
        when(appointments.findByStatusNotAndStartAtBetweenOrderByStartAt(any(), any(), any()))
                .thenReturn(List.of(automatic));
        ServiceRequest request = scheduledRequest(1L);
        when(requests.findAllById(any())).thenReturn(List.of(request));

        PlanDto plan = service.run(DISPATCHER, new PlanCommand(null, null, true, null));

        assertThat(plan.placements()).isEmpty();
        assertThat(plan.unplaced()).hasSize(1);
        assertThat(request.getStatus()).isEqualTo(RequestStatus.UNSCHEDULED);
        assertThat(automatic.getStatus()).isEqualTo(AppointmentStatus.CANCELLED);
        ArgumentCaptor<RequestStatusHistory> change = ArgumentCaptor.forClass(RequestStatusHistory.class);
        verify(history).save(change.capture());
        assertThat(change.getValue().getFromStatus()).isEqualTo(RequestStatus.SCHEDULED);
        assertThat(change.getValue().getToStatus()).isEqualTo(RequestStatus.UNSCHEDULED);
    }

    @Test
    void onlyTheSelectedRequestsArePlanned() {
        technician(Set.of("HVAC_BASIC"));
        ServiceRequest one = openRequest(1L, RequestStatus.NEW);
        ServiceRequest two = openRequest(2L, RequestStatus.NEW);
        openRequests(one, two);

        PlanDto plan = service().run(DISPATCHER, new PlanCommand(null, null, false, Set.of(2L)));

        assertThat(plan.placements()).hasSize(1);
        assertThat(plan.placements().get(0).requestId()).isEqualTo(2L);
        assertThat(one.getStatus()).isEqualTo(RequestStatus.NEW);
        assertThat(two.getStatus()).isEqualTo(RequestStatus.SCHEDULED);
    }

    // ---- notifications

    @Test
    void everyNewVisitIsReportedToTheNotificationService() {
        technician(Set.of("HVAC_BASIC"));
        ServiceRequest request = openRequest(1L, RequestStatus.NEW);
        openRequests(request);

        service().run(DISPATCHER, null);

        // no earlier visit (null), and the dispatcher who ran the plan is the actor
        verify(notifications).visitPlaced(eq(request), any(Appointment.class), isNull(), eq(9L));
    }

    @Test
    void aMovedVisitIsReportedTogetherWithTheVisitItReplaces() {
        PlanningService service = service();
        technician(Set.of("HVAC_BASIC"));
        openRequests();
        Appointment automatic = visit(11L, 1L, 10, 12, false);
        when(appointments.findByStatusNotAndStartAtBetweenOrderByStartAt(any(), any(), any()))
                .thenReturn(List.of(automatic));
        ServiceRequest request = scheduledRequest(1L);
        when(requests.findAllById(any())).thenReturn(List.of(request));

        service.run(DISPATCHER, new PlanCommand(null, null, true, null));

        verify(notifications).visitPlaced(eq(request), any(Appointment.class), eq(automatic), eq(9L));
    }

    @Test
    void aVisitThatLosesItsPlaceAndFindsNoneIsReportedAsCancelled() {
        PlanningService service = service();
        technician(Set.of("ELECTRICAL"));   // nobody can do the job any more
        openRequests();
        Appointment automatic = visit(11L, 1L, 10, 12, false);
        when(appointments.findByStatusNotAndStartAtBetweenOrderByStartAt(any(), any(), any()))
                .thenReturn(List.of(automatic));
        ServiceRequest request = scheduledRequest(1L);
        when(requests.findAllById(any())).thenReturn(List.of(request));

        service.run(DISPATCHER, new PlanCommand(null, null, true, null));

        verify(notifications).visitCancelled(request, automatic, Cause.NO_SLOT, 9L);
        verify(notifications, never()).visitPlaced(any(), any(), any(), any());
    }

    @Test
    void visitsReleasedByTheCallerAreRememberedAsTheEarlierVisit() {
        technician(Set.of("HVAC_BASIC"));
        ServiceRequest request = openRequest(1L, RequestStatus.UNSCHEDULED);   // the caller already released its visit
        openRequests(request);
        Appointment released = visit(11L, 1L, 13, 14, false);
        released.cancel();

        PlanDto plan = service().run(DISPATCHER, null, List.of(released));

        assertThat(plan.placements()).hasSize(1);
        assertThat(plan.placements().get(0).previousStartAt()).isEqualTo(at(13, 0));
        verify(notifications).visitPlaced(eq(request), any(Appointment.class), eq(released), eq(9L));
        verify(appointments, never()).flush();   // the caller already did that; this run cancels nothing itself
    }
}
