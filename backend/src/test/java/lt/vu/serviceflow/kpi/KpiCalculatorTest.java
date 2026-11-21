package lt.vu.serviceflow.kpi;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import lt.vu.serviceflow.kpi.KpiCalculator.CompletedRequest;
import lt.vu.serviceflow.kpi.KpiCalculator.Input;
import lt.vu.serviceflow.kpi.KpiCalculator.Kpi;
import lt.vu.serviceflow.kpi.KpiCalculator.OpenRequest;
import lt.vu.serviceflow.kpi.KpiCalculator.PlannedVisit;
import lt.vu.serviceflow.kpi.KpiCalculator.TechnicianFact;
import lt.vu.serviceflow.requests.RequestStatus;
import lt.vu.serviceflow.scheduling.core.TimeRange;
import lt.vu.serviceflow.scheduling.core.WorkSchedule;
import org.junit.jupiter.api.Test;

/** The period is Monday 16 to Friday 20 November 2026; "now" is Tuesday 17 November, 12:00 in Vilnius. */
class KpiCalculatorTest {

    private static final ZoneId ZONE = ZoneId.of("Europe/Vilnius");
    private static final LocalDate FROM = LocalDate.of(2026, 11, 16);
    private static final LocalDate TO = LocalDate.of(2026, 11, 20);
    private static final Instant NOW = at(17, 12, 0);

    private static Instant at(int day, int hour, int minute) {
        return LocalDateTime.of(2026, 11, day, hour, minute).atZone(ZONE).toInstant();
    }

    /** Monday to Friday, 08:00-17:00 (9 hours = 540 minutes a day). */
    private static WorkSchedule weekdays() {
        Map<DayOfWeek, WorkSchedule.Hours> days = new EnumMap<>(DayOfWeek.class);
        for (DayOfWeek d : new DayOfWeek[] {DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
                DayOfWeek.THURSDAY, DayOfWeek.FRIDAY}) {
            days.put(d, new WorkSchedule.Hours(LocalTime.of(8, 0), LocalTime.of(17, 0)));
        }
        return new WorkSchedule(days);
    }

    private static TechnicianFact tom(boolean active, List<TimeRange> absences) {
        return new TechnicianFact(7L, "Tom", active, weekdays(), absences);
    }

    private static Input input(List<RequestStatus> created, List<CompletedRequest> completed, List<OpenRequest> open,
                               List<PlannedVisit> visits, List<TechnicianFact> technicians) {
        return new Input(FROM, TO, ZONE, NOW, created, completed, open, visits, technicians);
    }

    private static Input empty(List<TechnicianFact> technicians) {
        return input(List.of(), List.of(), List.of(), List.of(), technicians);
    }

    @Test
    void anEmptyPeriodGivesZerosAndNoPercentages() {
        Kpi kpi = KpiCalculator.calculate(empty(List.of()));

        assertThat(kpi.requests().created()).isEqualTo(0);
        assertThat(kpi.sla().completed()).isEqualTo(0);
        assertThat(kpi.sla().share()).isNull();
        assertThat(kpi.workload().visits()).isEqualTo(0);
        assertThat(kpi.workload().utilizationPercent()).isNull();
        assertThat(kpi.workload().averageWaitHours()).isNull();
        assertThat(kpi.technicians()).isEmpty();
    }

    @Test
    void requestsAreCountedByStatusAndEveryStatusIsPresent() {
        Kpi kpi = KpiCalculator.calculate(input(
                List.of(RequestStatus.NEW, RequestStatus.SCHEDULED, RequestStatus.SCHEDULED, RequestStatus.COMPLETED),
                List.of(), List.of(), List.of(), List.of()));

        assertThat(kpi.requests().created()).isEqualTo(4);
        assertThat(kpi.requests().byStatus().get(RequestStatus.SCHEDULED)).isEqualTo(2);
        assertThat(kpi.requests().byStatus().get(RequestStatus.NEW)).isEqualTo(1);
        assertThat(kpi.requests().byStatus().get(RequestStatus.CANCELLED)).isEqualTo(0);
        assertThat(kpi.requests().byStatus().size()).isEqualTo(RequestStatus.values().length);
    }

    @Test
    void theSlaShareIsTheCompletedRequestsThatMadeTheirDeadline() {
        Kpi kpi = KpiCalculator.calculate(input(List.of(),
                List.of(new CompletedRequest(at(16, 10, 0), at(16, 12, 0)),    // in time
                        new CompletedRequest(at(16, 12, 0), at(16, 12, 0)),    // exactly at the deadline: in time
                        new CompletedRequest(at(17, 9, 0), at(16, 17, 0)),     // late
                        new CompletedRequest(at(18, 9, 0), at(19, 9, 0))),     // in time
                List.of(), List.of(), List.of()));

        assertThat(kpi.sla().completed()).isEqualTo(4);
        assertThat(kpi.sla().completedInSla()).isEqualTo(3);
        assertThat(kpi.sla().share()).isEqualTo(75.0);
    }

    @Test
    void onlyOpenRequestsPastTheirDeadlineAreOverdue() {
        Kpi kpi = KpiCalculator.calculate(input(List.of(), List.of(),
                List.of(new OpenRequest(at(17, 11, 0)), new OpenRequest(at(17, 12, 0)), new OpenRequest(at(18, 8, 0))),
                List.of(), List.of()));

        assertThat(kpi.sla().overdue()).isEqualTo(1);   // 11:00 is past; 12:00 is "now" and not yet late
    }

    @Test
    void aVisitEndingAfterTheDeadlineIsPlannedLateUnlessItIsFinished() {
        PlannedVisit late = new PlannedVisit(7L, at(18, 9, 0), at(18, 10, 0), 10, at(16, 8, 0), at(18, 9, 30), false);
        PlannedVisit fine = new PlannedVisit(7L, at(18, 11, 0), at(18, 12, 0), 10, at(16, 8, 0), at(19, 9, 0), false);
        PlannedVisit doneLate = new PlannedVisit(7L, at(16, 9, 0), at(16, 10, 0), 10, at(16, 8, 0), at(16, 9, 30), true);

        Kpi kpi = KpiCalculator.calculate(input(List.of(), List.of(), List.of(), List.of(late, fine, doneLate),
                List.of(tom(true, List.of()))));

        assertThat(kpi.sla().plannedLate()).isEqualTo(1);
    }

    @Test
    void workDrivingAndUtilizationAreCountedPerTechnician() {
        // Five working days x 540 minutes = 2700 available minutes.
        PlannedVisit one = new PlannedVisit(7L, at(16, 8, 0), at(16, 10, 0), 20, at(15, 8, 0), at(20, 8, 0), false);   // 120 + 20
        PlannedVisit two = new PlannedVisit(7L, at(17, 13, 0), at(17, 14, 30), 30, at(15, 8, 0), at(20, 8, 0), false); // 90 + 30

        Kpi kpi = KpiCalculator.calculate(input(List.of(), List.of(), List.of(), List.of(one, two),
                List.of(tom(true, List.of()))));

        KpiCalculator.TechnicianLoad load = kpi.technicians().get(0);
        assertThat(load.visits()).isEqualTo(2);
        assertThat(load.workMinutes()).isEqualTo(210);
        assertThat(load.drivingMinutes()).isEqualTo(50);
        assertThat(load.availableMinutes()).isEqualTo(2700);
        assertThat(load.utilizationPercent()).isEqualTo(9.6);   // 260 / 2700 = 9.63 %
        assertThat(kpi.workload().visits()).isEqualTo(2);
        assertThat(kpi.workload().workMinutes()).isEqualTo(210);
        assertThat(kpi.workload().drivingMinutes()).isEqualTo(50);
        assertThat(kpi.workload().utilizationPercent()).isEqualTo(9.6);
    }

    @Test
    void anAbsenceReducesTheAvailableTime() {
        // Wednesday 18 Nov all day (540 min) and Thursday 19 Nov 08:00-12:00 (240 min): 2700 - 780 = 1920.
        List<TimeRange> absences = List.of(new TimeRange(at(18, 0, 0), at(19, 0, 0)),
                new TimeRange(at(19, 6, 0), at(19, 12, 0)));

        Kpi kpi = KpiCalculator.calculate(empty(List.of(tom(true, absences))));

        assertThat(kpi.technicians().get(0).availableMinutes()).isEqualTo(1920);
    }

    @Test
    void overlappingAbsencesAreCountedOnlyOnce() {
        List<TimeRange> absences = List.of(new TimeRange(at(18, 8, 0), at(18, 12, 0)),
                new TimeRange(at(18, 10, 0), at(18, 14, 0)));   // together 08:00-14:00 = 360 min

        Kpi kpi = KpiCalculator.calculate(empty(List.of(tom(true, absences))));

        assertThat(kpi.technicians().get(0).availableMinutes()).isEqualTo(2700 - 360);
    }

    @Test
    void anInactiveTechnicianHasNoAvailableTimeAndStaysOutOfTheTotals() {
        PlannedVisit visit = new PlannedVisit(7L, at(16, 8, 0), at(16, 9, 0), 0, at(15, 8, 0), at(20, 8, 0), false);

        Kpi kpi = KpiCalculator.calculate(input(List.of(), List.of(), List.of(), List.of(visit),
                List.of(tom(false, List.of()))));

        assertThat(kpi.technicians().get(0).availableMinutes()).isEqualTo(0);
        assertThat(kpi.technicians().get(0).utilizationPercent()).isNull();
        assertThat(kpi.workload().availableMinutes()).isEqualTo(0);
        assertThat(kpi.workload().utilizationPercent()).isNull();
        assertThat(kpi.workload().visits()).isEqualTo(1);   // the visit still exists
    }

    @Test
    void theAverageWaitIsMeasuredFromCreationToTheStartOfTheVisit() {
        PlannedVisit first = new PlannedVisit(7L, at(17, 8, 0), at(17, 9, 0), 0, at(16, 8, 0), at(20, 8, 0), false);   // 24 h
        PlannedVisit second = new PlannedVisit(7L, at(17, 12, 0), at(17, 13, 0), 0, at(17, 6, 0), at(20, 8, 0), false); // 6 h

        Kpi kpi = KpiCalculator.calculate(input(List.of(), List.of(), List.of(), List.of(first, second),
                List.of(tom(true, List.of()))));

        assertThat(kpi.workload().averageWaitHours()).isEqualTo(15.0);
    }

    @Test
    void techniciansAreListedByName() {
        TechnicianFact zoe = new TechnicianFact(8L, "zoe", true, weekdays(), List.of());
        TechnicianFact anna = new TechnicianFact(9L, "Anna", true, weekdays(), List.of());

        Kpi kpi = KpiCalculator.calculate(empty(List.of(zoe, anna)));

        assertThat(kpi.technicians().get(0).name()).isEqualTo("Anna");
        assertThat(kpi.technicians().get(1).name()).isEqualTo("zoe");
    }
}
