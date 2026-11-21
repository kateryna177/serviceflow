package lt.vu.serviceflow.workorders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import lt.vu.serviceflow.catalog.ServiceType;
import lt.vu.serviceflow.common.BadRequestException;
import lt.vu.serviceflow.common.ConflictException;
import lt.vu.serviceflow.common.NotFoundException;
import lt.vu.serviceflow.requests.Actor;
import lt.vu.serviceflow.requests.RequestStatus;
import lt.vu.serviceflow.requests.RequestStatusHistory;
import lt.vu.serviceflow.requests.RequestStatusHistoryRepository;
import lt.vu.serviceflow.requests.ServiceRequest;
import lt.vu.serviceflow.requests.ServiceRequestRepository;
import lt.vu.serviceflow.requests.Urgency;
import lt.vu.serviceflow.scheduling.Appointment;
import lt.vu.serviceflow.scheduling.AppointmentRepository;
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

/**
 * Scenarios of the technician's work. "Now" is Monday 23 Nov 2026, 08:00 in Vilnius; technician 7 has visit 100
 * (request 1, customer 5), which carries work order 500.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class WorkOrderServiceTest {

    private static final ZoneId ZONE = ZoneId.of("Europe/Vilnius");
    private static final Instant NOW = Instant.parse("2026-11-23T06:00:00Z");
    private static final Actor TECH = new Actor(7L, false);
    private static final Actor OTHER_TECH = new Actor(8L, false);

    @Mock WorkOrderRepository workOrders;
    @Mock WorkOrderPartRepository workOrderParts;
    @Mock SparePartRepository spareParts;
    @Mock AppointmentRepository appointments;
    @Mock ServiceRequestRepository requests;
    @Mock RequestStatusHistoryRepository history;
    @Mock UserRepository users;
    @Mock SettingsService settings;

    private WorkOrderService service() {
        when(settings.planning()).thenReturn(new PlanningSettings(new TravelModel(40, 1.3), ZONE));
        return new WorkOrderService(workOrders, workOrderParts, spareParts, appointments, requests, history, users,
                settings, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    // ---- fixtures: visit 100 of technician 7 for request 1 of customer 5, with work order 500

    private Appointment visit;
    private WorkOrder order;
    private ServiceRequest request;

    private void fixtures() {
        visit = new Appointment(1L, 7L, NOW.plus(Duration.ofHours(1)), NOW.plus(Duration.ofHours(2)), 7,
                AppointmentStatus.CONFIRMED, true, "assigned");
        ReflectionTestUtils.setField(visit, "id", 100L);
        order = new WorkOrder(100L, NOW);
        order.assign();
        ReflectionTestUtils.setField(order, "id", 500L);

        ServiceType type = new ServiceType();
        type.update("AC_REPAIR", "Air conditioner repair", null, 60, 4, 24, true, Set.of());
        request = new ServiceRequest(5L, type, null, "Unit does not cool", "Tilzes 1", "Siauliai", 55.93, 23.31,
                null, null, Urgency.NORMAL, 4, NOW.plus(Duration.ofHours(24)), NOW);
        ReflectionTestUtils.setField(request, "id", 1L);
        request.moveTo(RequestStatus.SCHEDULED, NOW);

        AppUser customer = new AppUser("c@serviceflow.test", "hash", "Customer One", "+37060000000", Role.CUSTOMER);
        ReflectionTestUtils.setField(customer, "id", 5L);
        AppUser technician = new AppUser("t@serviceflow.test", "hash", "Tom Technician", null, Role.TECHNICIAN);
        ReflectionTestUtils.setField(technician, "id", 7L);

        when(workOrders.findById(500L)).thenReturn(Optional.of(order));
        when(appointments.findById(100L)).thenReturn(Optional.of(visit));
        when(requests.findById(1L)).thenReturn(Optional.of(request));
        when(users.findById(5L)).thenReturn(Optional.of(customer));
        when(users.findById(7L)).thenReturn(Optional.of(technician));
    }

    /** The technician has arrived: order, visit and request are all in progress. */
    private void started() {
        fixtures();
        order.start(NOW);
        visit.start();
        request.moveTo(RequestStatus.IN_PROGRESS, NOW);
    }

    private static SparePart part(long id, String sku, String name) {
        SparePart p = new SparePart(sku, name, 40, 10);
        ReflectionTestUtils.setField(p, "id", id);
        return p;
    }

    private static CompleteWorkRequest done(CompleteWorkRequest.PartLine... lines) {
        return new CompleteWorkRequest("Replaced the filter", List.of(lines));
    }

    // ---- opening and closing

    @Test
    void openCreatesAnAssignedOrderForTheVisit() {
        fixtures();
        when(workOrders.save(any(WorkOrder.class))).thenAnswer(inv -> inv.getArgument(0));

        WorkOrder opened = service().open(visit);

        assertThat(opened.getAppointmentId()).isEqualTo(100L);
        assertThat(opened.getStatus()).isEqualTo(WorkOrderStatus.ASSIGNED);
    }

    @Test
    void closingAVisitCancelsItsOrder() {
        fixtures();
        when(workOrders.findByAppointmentId(100L)).thenReturn(Optional.of(order));

        service().closeFor(100L);

        assertThat(order.getStatus()).isEqualTo(WorkOrderStatus.CANCELLED);
    }

    @Test
    void closingAVisitWithoutAnOrderIsHarmless() {
        when(workOrders.findByAppointmentId(100L)).thenReturn(Optional.empty());

        service().closeFor(100L);          // no exception
    }

    // ---- starting

    @Test
    void startMovesTheOrderTheVisitAndTheRequestAndWritesHistory() {
        fixtures();

        MyVisitDto dto = service().start(TECH, 500L);

        assertThat(order.getStatus()).isEqualTo(WorkOrderStatus.IN_PROGRESS);
        assertThat(order.getStartedAt()).isEqualTo(NOW);
        assertThat(visit.getStatus()).isEqualTo(AppointmentStatus.IN_PROGRESS);
        assertThat(request.getStatus()).isEqualTo(RequestStatus.IN_PROGRESS);
        ArgumentCaptor<RequestStatusHistory> change = ArgumentCaptor.forClass(RequestStatusHistory.class);
        verify(history).save(change.capture());
        assertThat(change.getValue().getFromStatus()).isEqualTo(RequestStatus.SCHEDULED);
        assertThat(change.getValue().getToStatus()).isEqualTo(RequestStatus.IN_PROGRESS);
        assertThat(change.getValue().getChangedBy()).isEqualTo(7L);
        assertThat(change.getValue().getComment()).contains("Tom Technician");
        assertThat(dto.status()).isEqualTo(WorkOrderStatus.IN_PROGRESS);
        assertThat(dto.customerName()).isEqualTo("Customer One");
        assertThat(dto.customerPhone()).isEqualTo("+37060000000");
    }

    @Test
    void aTechnicianCannotStartAnotherTechniciansOrder() {
        fixtures();

        assertThatThrownBy(() -> service().start(OTHER_TECH, 500L)).isInstanceOf(NotFoundException.class);
        assertThat(order.getStatus()).isEqualTo(WorkOrderStatus.ASSIGNED);
        verify(history, never()).save(any());
    }

    @Test
    void aTechnicianCannotStartASecondJobWhileOneIsInProgress() {
        fixtures();
        when(appointments.existsByTechnicianIdAndStatus(7L, AppointmentStatus.IN_PROGRESS)).thenReturn(true);

        assertThatThrownBy(() -> service().start(TECH, 500L))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("in progress");
        assertThat(order.getStatus()).isEqualTo(WorkOrderStatus.ASSIGNED);
        assertThat(request.getStatus()).isEqualTo(RequestStatus.SCHEDULED);
    }

    @Test
    void anOrderCannotBeStartedTwice() {
        started();

        assertThatThrownBy(() -> service().start(TECH, 500L)).isInstanceOf(ConflictException.class);
        verify(history, never()).save(any());
    }

    // ---- completing

    @Test
    void completeWritesOffThePartsAndFinishesOrderVisitAndRequest() {
        started();
        when(spareParts.findById(10L)).thenReturn(Optional.of(part(10L, "FLT-AC-01", "AC filter")));
        when(spareParts.writeOff(10L, 2)).thenReturn(1);

        MyVisitDto dto = service().complete(TECH, 500L,
                new CompleteWorkRequest("  Replaced the filter ", List.of(new CompleteWorkRequest.PartLine(10L, 2))));

        verify(spareParts).writeOff(10L, 2);
        ArgumentCaptor<WorkOrderPart> line = ArgumentCaptor.forClass(WorkOrderPart.class);
        verify(workOrderParts).save(line.capture());
        assertThat(line.getValue().getId().getWorkOrderId()).isEqualTo(500L);
        assertThat(line.getValue().getId().getSparePartId()).isEqualTo(10L);
        assertThat(line.getValue().getQuantity()).isEqualTo(2);

        assertThat(order.getStatus()).isEqualTo(WorkOrderStatus.COMPLETED);
        assertThat(order.getWorkSummary()).isEqualTo("Replaced the filter");
        assertThat(order.getCompletedAt()).isEqualTo(NOW);
        assertThat(visit.getStatus()).isEqualTo(AppointmentStatus.DONE);
        assertThat(request.getStatus()).isEqualTo(RequestStatus.COMPLETED);
        ArgumentCaptor<RequestStatusHistory> change = ArgumentCaptor.forClass(RequestStatusHistory.class);
        verify(history).save(change.capture());
        assertThat(change.getValue().getFromStatus()).isEqualTo(RequestStatus.IN_PROGRESS);
        assertThat(change.getValue().getToStatus()).isEqualTo(RequestStatus.COMPLETED);
        assertThat(dto.parts()).extracting(PartUsageDto::sku, PartUsageDto::quantity)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("FLT-AC-01", 2));
    }

    @Test
    void completeWithoutPartsIsAllowed() {
        started();

        service().complete(TECH, 500L, new CompleteWorkRequest("Cleaned the unit", null));

        verify(spareParts, never()).writeOff(anyLong(), anyInt());
        assertThat(order.getStatus()).isEqualTo(WorkOrderStatus.COMPLETED);
    }

    @Test
    void linesForTheSamePartAreAddedTogether() {
        started();
        when(spareParts.findById(10L)).thenReturn(Optional.of(part(10L, "FLT-AC-01", "AC filter")));
        when(spareParts.writeOff(10L, 3)).thenReturn(1);

        service().complete(TECH, 500L, done(new CompleteWorkRequest.PartLine(10L, 1),
                new CompleteWorkRequest.PartLine(10L, 2)));

        verify(spareParts, times(1)).writeOff(anyLong(), anyInt());
        verify(spareParts).writeOff(10L, 3);
    }

    @Test
    void completeIsRefusedWhenThereIsNotEnoughStock() {
        started();
        when(spareParts.findById(10L)).thenReturn(Optional.of(part(10L, "FLT-AC-01", "AC filter")));
        when(spareParts.writeOff(10L, 50)).thenReturn(0);

        assertThatThrownBy(() -> service().complete(TECH, 500L, done(new CompleteWorkRequest.PartLine(10L, 50))))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("AC filter")
                .hasMessageContaining("50");
        verify(workOrderParts, never()).save(any());
        verify(history, never()).save(any());       // the whole completion is rolled back by the transaction
    }

    @Test
    void completeIsRefusedForAnUnknownPart() {
        started();
        when(spareParts.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service().complete(TECH, 500L, done(new CompleteWorkRequest.PartLine(99L, 1))))
                .isInstanceOf(NotFoundException.class);
        verify(spareParts, never()).writeOff(anyLong(), anyInt());
    }

    @Test
    void completeNeedsADescriptionOfTheWork() {
        started();

        assertThatThrownBy(() -> service().complete(TECH, 500L, new CompleteWorkRequest("   ", List.of())))
                .isInstanceOf(BadRequestException.class);
        verify(workOrders, never()).findById(any());
    }

    @Test
    void completeIsRefusedForAnOrderThatWasNotStarted() {
        fixtures();

        assertThatThrownBy(() -> service().complete(TECH, 500L, done()))
                .isInstanceOf(ConflictException.class);
        verify(spareParts, never()).writeOff(anyLong(), anyInt());
        verify(history, never()).save(any());
    }

    @Test
    void aTechnicianCannotCompleteAnotherTechniciansOrder() {
        started();

        assertThatThrownBy(() -> service().complete(OTHER_TECH, 500L, done()))
                .isInstanceOf(NotFoundException.class);
        assertThat(order.getStatus()).isEqualTo(WorkOrderStatus.IN_PROGRESS);
    }

    // ---- the day

    @Test
    void myDayUsesTheBusinessTimeZoneForTheWindowAndShowsOnlyOwnJobs() {
        fixtures();
        when(appointments.findByTechnicianIdAndStatusAndStartAtBeforeOrderByStartAt(eq(7L),
                eq(AppointmentStatus.IN_PROGRESS), any())).thenReturn(List.of());
        when(appointments.findByTechnicianIdAndStatusNotAndStartAtBetweenOrderByStartAt(eq(7L),
                eq(AppointmentStatus.CANCELLED), any(), any())).thenReturn(List.of(visit));
        when(workOrders.findByAppointmentIdIn(any())).thenReturn(List.of(order));
        when(requests.findAllById(any())).thenReturn(List.of(request));
        AppUser customer = new AppUser("c@serviceflow.test", "hash", "Customer One", "+37060000000", Role.CUSTOMER);
        ReflectionTestUtils.setField(customer, "id", 5L);
        when(users.findAllById(any())).thenReturn(List.of(customer));
        when(workOrderParts.findByIdWorkOrderIdIn(any())).thenReturn(List.of(new WorkOrderPart(500L, 10L, 2)));
        when(spareParts.findAllById(any())).thenReturn(List.of(part(10L, "FLT-AC-01", "AC filter")));

        List<MyVisitDto> day = service().myDay(TECH, LocalDate.of(2026, 11, 23));

        ArgumentCaptor<Instant> from = ArgumentCaptor.forClass(Instant.class);
        ArgumentCaptor<Instant> to = ArgumentCaptor.forClass(Instant.class);
        verify(appointments).findByTechnicianIdAndStatusNotAndStartAtBetweenOrderByStartAt(eq(7L),
                eq(AppointmentStatus.CANCELLED), from.capture(), to.capture());
        assertThat(from.getValue()).isEqualTo(Instant.parse("2026-11-22T22:00:00Z"));    // midnight in Vilnius (UTC+2)
        assertThat(to.getValue()).isEqualTo(Instant.parse("2026-11-23T21:59:59.999Z"));

        assertThat(day).hasSize(1);
        assertThat(day.get(0).workOrderId()).isEqualTo(500L);
        assertThat(day.get(0).serviceTypeName()).isEqualTo("Air conditioner repair");
        assertThat(day.get(0).customerName()).isEqualTo("Customer One");
        assertThat(day.get(0).parts()).hasSize(1);
        assertThat(day.get(0).travelMinutesBefore()).isEqualTo(7);
    }

    @Test
    void myDayDefaultsToTodayAndKeepsAForgottenJobInProgress() {
        started();
        when(appointments.findByTechnicianIdAndStatusAndStartAtBeforeOrderByStartAt(eq(7L),
                eq(AppointmentStatus.IN_PROGRESS), any())).thenReturn(List.of(visit));
        when(appointments.findByTechnicianIdAndStatusNotAndStartAtBetweenOrderByStartAt(eq(7L),
                eq(AppointmentStatus.CANCELLED), any(), any())).thenReturn(List.of());
        when(workOrders.findByAppointmentIdIn(any())).thenReturn(List.of(order));
        when(requests.findAllById(any())).thenReturn(List.of(request));

        List<MyVisitDto> day = service().myDay(TECH, null);

        assertThat(day).hasSize(1);
        assertThat(day.get(0).status()).isEqualTo(WorkOrderStatus.IN_PROGRESS);
        ArgumentCaptor<Instant> before = ArgumentCaptor.forClass(Instant.class);
        verify(appointments).findByTechnicianIdAndStatusAndStartAtBeforeOrderByStartAt(eq(7L),
                eq(AppointmentStatus.IN_PROGRESS), before.capture());
        assertThat(before.getValue()).isEqualTo(Instant.parse("2026-11-22T22:00:00Z"));   // start of "today"
    }

    @Test
    void myDayWithNoJobsIsEmpty() {
        when(appointments.findByTechnicianIdAndStatusAndStartAtBeforeOrderByStartAt(eq(7L),
                eq(AppointmentStatus.IN_PROGRESS), any())).thenReturn(List.of());
        when(appointments.findByTechnicianIdAndStatusNotAndStartAtBetweenOrderByStartAt(eq(7L),
                eq(AppointmentStatus.CANCELLED), any(), any())).thenReturn(List.of());

        assertThat(service().myDay(TECH, LocalDate.of(2026, 11, 24))).isEmpty();
    }

    // ---- the request page

    @Test
    void summaryShowsTheOrderWithItsParts() {
        fixtures();
        order.start(NOW);
        order.complete("Replaced the filter", NOW.plusSeconds(1800));
        when(workOrders.findByAppointmentId(100L)).thenReturn(Optional.of(order));
        when(workOrderParts.findByIdWorkOrderIdIn(any())).thenReturn(List.of(new WorkOrderPart(500L, 10L, 2)));
        when(spareParts.findAllById(any())).thenReturn(List.of(part(10L, "FLT-AC-01", "AC filter")));

        WorkOrderDto dto = service().summaryFor(100L).orElseThrow();

        assertThat(dto.status()).isEqualTo(WorkOrderStatus.COMPLETED);
        assertThat(dto.workSummary()).isEqualTo("Replaced the filter");
        assertThat(dto.parts()).extracting(PartUsageDto::name).containsExactly("AC filter");
    }

    @Test
    void summaryOfAVisitWithoutAnOrderIsEmpty() {
        when(workOrders.findByAppointmentId(100L)).thenReturn(Optional.empty());

        assertThat(service().summaryFor(100L)).isEmpty();
    }
}
