package lt.vu.serviceflow.kpi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import lt.vu.serviceflow.catalog.ServiceType;
import lt.vu.serviceflow.common.BadRequestException;
import lt.vu.serviceflow.kpi.KpiCalculator.Kpi;
import lt.vu.serviceflow.requests.RequestStatus;
import lt.vu.serviceflow.requests.ServiceRequest;
import lt.vu.serviceflow.requests.ServiceRequestRepository;
import lt.vu.serviceflow.requests.Urgency;
import lt.vu.serviceflow.resources.Technician;
import lt.vu.serviceflow.resources.TechnicianAvailability;
import lt.vu.serviceflow.resources.TechnicianAvailabilityService;
import lt.vu.serviceflow.resources.TechnicianRepository;
import lt.vu.serviceflow.scheduling.Appointment;
import lt.vu.serviceflow.scheduling.AppointmentRepository;
import lt.vu.serviceflow.scheduling.AppointmentStatus;
import lt.vu.serviceflow.scheduling.PlanningSettings;
import lt.vu.serviceflow.scheduling.SettingsService;
import lt.vu.serviceflow.scheduling.core.TravelModel;
import lt.vu.serviceflow.users.AppUser;
import lt.vu.serviceflow.users.Role;
import lt.vu.serviceflow.users.UserRepository;
import lt.vu.serviceflow.workorders.WorkOrder;
import lt.vu.serviceflow.workorders.WorkOrderRepository;
import lt.vu.serviceflow.workorders.WorkOrderStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;

/** "Now" is Tuesday 17 November 2026, 12:00 in Vilnius; the period is 16-20 November. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class KpiServiceTest {

    private static final ZoneId ZONE = ZoneId.of("Europe/Vilnius");
    private static final Instant NOW = at(17, 12, 0);
    private static final LocalDate FROM = LocalDate.of(2026, 11, 16);
    private static final LocalDate TO = LocalDate.of(2026, 11, 20);

    @Mock ServiceRequestRepository requests;
    @Mock AppointmentRepository appointments;
    @Mock WorkOrderRepository workOrders;
    @Mock TechnicianRepository technicians;
    @Mock TechnicianAvailabilityService availability;
    @Mock UserRepository users;
    @Mock SettingsService settings;

    private static Instant at(int day, int hour, int minute) {
        return LocalDateTime.of(2026, 11, day, hour, minute).atZone(ZONE).toInstant();
    }

    private KpiService service() {
        when(settings.planning()).thenReturn(new PlanningSettings(new TravelModel(40, 1.3), ZONE));
        return new KpiService(requests, appointments, workOrders, technicians, availability, users, settings,
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private static ServiceRequest request(long id, Instant created, Instant sla) {
        ServiceType type = new ServiceType();
        type.update("AC_REPAIR", "Air conditioner repair", null, 60, 4, 24, true, Set.of());
        ServiceRequest r = new ServiceRequest(5L, type, null, null, "Tilzes 1", "Siauliai", 55.93, 23.31, null, null,
                Urgency.NORMAL, 4, sla, created);
        ReflectionTestUtils.setField(r, "id", id);
        return r;
    }

    /** One technician (7) working Monday-Friday 08:00-17:00, so 2700 available minutes in the period. */
    private void technician() {
        when(technicians.findAll()).thenReturn(List.of(new Technician(7L, 55.93, 23.31)));
        AppUser tom = new AppUser("tom@serviceflow.test", "x", "Tom Technician", null, Role.TECHNICIAN);
        ReflectionTestUtils.setField(tom, "id", 7L);
        when(users.findAllById(any())).thenReturn(List.of(tom));
        List<TechnicianAvailability.Day> days = List.of(1, 2, 3, 4, 5).stream()
                .map(d -> new TechnicianAvailability.Day(d, LocalTime.of(8, 0), LocalTime.of(17, 0))).toList();
        when(availability.load(7L)).thenReturn(new TechnicianAvailability(7L, true, 55.93, 23.31, Set.of(), days, List.of()));
    }

    @Test
    void theFiguresComeFromTheRequestsVisitsAndCompletedOrders() {
        technician();
        ServiceRequest done = request(1L, at(16, 8, 0), at(17, 9, 0));        // completed at 08:55: in time
        done.moveTo(RequestStatus.SCHEDULED, NOW);
        done.moveTo(RequestStatus.IN_PROGRESS, NOW);
        done.moveTo(RequestStatus.COMPLETED, NOW);
        ServiceRequest planned = request(2L, at(16, 8, 0), at(18, 9, 30));    // visit ends 10:00: too late
        planned.moveTo(RequestStatus.SCHEDULED, NOW);
        ServiceRequest waiting = request(3L, at(15, 8, 0), at(16, 8, 0));     // overdue, created before the period
        waiting.moveTo(RequestStatus.UNSCHEDULED, NOW);
        when(requests.findByCreatedAtBetween(any(), any())).thenReturn(List.of(done, planned));
        when(requests.findByStatusInOrderByPriorityWeightDescSlaDeadlineAsc(any())).thenReturn(List.of(waiting));
        when(requests.findAllById(any())).thenReturn(List.of(done, planned));

        Appointment visitOne = new Appointment(1L, 7L, at(17, 8, 0), at(17, 9, 0), 15, AppointmentStatus.DONE, false, "x");
        ReflectionTestUtils.setField(visitOne, "id", 11L);
        Appointment visitTwo = new Appointment(2L, 7L, at(18, 9, 0), at(18, 10, 0), 20, AppointmentStatus.CONFIRMED, false, "x");
        ReflectionTestUtils.setField(visitTwo, "id", 12L);
        when(appointments.findByStatusNotAndStartAtBetweenOrderByStartAt(any(), any(), any()))
                .thenReturn(List.of(visitOne, visitTwo));
        when(appointments.findAllById(any())).thenReturn(List.of(visitOne));
        WorkOrder order = new WorkOrder(11L, at(17, 7, 0));
        order.assign();
        order.start(at(17, 8, 0));
        order.complete("done", at(17, 8, 55));
        when(workOrders.findByStatusAndCompletedAtBetween(any(WorkOrderStatus.class), any(), any())).thenReturn(List.of(order));

        Kpi kpi = service().kpi(FROM, TO);

        assertThat(kpi.requests().created()).isEqualTo(2);
        assertThat(kpi.sla().completed()).isEqualTo(1);
        assertThat(kpi.sla().share()).isEqualTo(100.0);
        assertThat(kpi.sla().plannedLate()).isEqualTo(1);
        assertThat(kpi.sla().overdue()).isEqualTo(1);
        assertThat(kpi.workload().visits()).isEqualTo(2);
        assertThat(kpi.workload().workMinutes()).isEqualTo(120);
        assertThat(kpi.workload().drivingMinutes()).isEqualTo(35);
        assertThat(kpi.workload().availableMinutes()).isEqualTo(2700);
        assertThat(kpi.workload().averageWaitHours()).isEqualTo(36.5);
        assertThat(kpi.technicians().get(0).name()).isEqualTo("Tom Technician");
    }

    @Test
    void withoutDatesThePeriodIsSevenDaysBackAndSevenDaysAhead() {
        Kpi kpi = service().kpi(null, null);

        assertThat(kpi.from()).isEqualTo(LocalDate.of(2026, 11, 10));
        assertThat(kpi.to()).isEqualTo(LocalDate.of(2026, 11, 24));
    }

    @Test
    void anEndBeforeTheStartIsRejected() {
        assertThatThrownBy(() -> service().kpi(TO, FROM)).isInstanceOf(BadRequestException.class)
                .hasMessageContaining("end date");
    }

    @Test
    void aPeriodLongerThanAYearIsRejected() {
        assertThatThrownBy(() -> service().kpi(LocalDate.of(2025, 1, 1), FROM)).isInstanceOf(BadRequestException.class)
                .hasMessageContaining("366");
    }
}
