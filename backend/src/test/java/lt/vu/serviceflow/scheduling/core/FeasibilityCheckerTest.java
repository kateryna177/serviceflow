package lt.vu.serviceflow.scheduling.core;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lt.vu.serviceflow.scheduling.core.Violation.Type;
import org.junit.jupiter.api.Test;

/**
 * The scenarios of the hard constraints. Local time in Vilnius is UTC+2 in November.
 * Base case: Monday 16 Nov 2026, the technician works Mon-Fri 08:00-17:00, home and job are at the
 * same point (no driving), the job lasts 60 minutes and starts at 10:00.
 */
class FeasibilityCheckerTest {

    private static final ZoneId ZONE = ZoneId.of("Europe/Vilnius");
    private static final LocalDate MONDAY = LocalDate.of(2026, 11, 16);
    private static final GeoPoint CENTER = new GeoPoint(55.9349, 23.3137);
    private static final GeoPoint FAR = new GeoPoint(56.0349, 23.3137);   // ~22 minutes away by the model
    private static final TravelModel TRAVEL = new TravelModel(40, 1.3);

    private static Instant at(LocalDate day, int hour, int minute) {
        return day.atTime(hour, minute).atZone(ZONE).toInstant();
    }

    private static WorkSchedule weekdays() {
        Map<DayOfWeek, WorkSchedule.Hours> days = new EnumMap<>(DayOfWeek.class);
        for (DayOfWeek d : List.of(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
                DayOfWeek.THURSDAY, DayOfWeek.FRIDAY)) {
            days.put(d, new WorkSchedule.Hours(LocalTime.of(8, 0), LocalTime.of(17, 0)));
        }
        return new WorkSchedule(days);
    }

    /** Builder of the base case with a few knobs that the tests turn. */
    private static final class Case {
        Instant now = at(MONDAY, 7, 0);
        boolean active = true;
        Set<String> has = Set.of("HVAC_BASIC", "REFRIGERANT");
        Set<String> needs = Set.of("HVAC_BASIC");
        GeoPoint location = CENTER;
        Instant start = at(MONDAY, 10, 0);
        List<TimeRange> absences = List.of();
        List<Visit> others = List.of();
        Instant sla = at(MONDAY.plusDays(1), 12, 0);
        Instant preferredFrom = null;
        Instant preferredTo = null;

        FeasibilityResult run() {
            return FeasibilityChecker.check(new AssignmentProposal(now, ZONE, active, has, needs, CENTER,
                    weekdays(), absences, others, location, start, Duration.ofMinutes(60), TRAVEL,
                    sla, preferredFrom, preferredTo));
        }
    }

    private static List<Type> types(FeasibilityResult r) {
        return r.violations().stream().map(Violation::type).toList();
    }

    @Test
    void feasibleWhenEverythingFits() {
        FeasibilityResult r = new Case().run();

        assertThat(r.isFeasible()).isTrue();
        assertThat(r.warnings()).isEmpty();
        assertThat(r.travelMinutesBefore()).isZero();
        assertThat(r.end()).isEqualTo(at(MONDAY, 11, 0));
    }

    @Test
    void missingSkillIsRejected() {
        Case c = new Case();
        c.needs = Set.of("HVAC_BASIC", "ELECTRICAL");
        assertThat(types(c.run())).containsExactly(Type.MISSING_SKILL);
    }

    @Test
    void inactiveTechnicianIsRejected() {
        Case c = new Case();
        c.active = false;
        assertThat(types(c.run())).containsExactly(Type.TECHNICIAN_INACTIVE);
    }

    @Test
    void startInThePastIsRejected() {
        Case c = new Case();
        c.now = at(MONDAY, 10, 30);
        assertThat(types(c.run())).containsExactly(Type.START_IN_PAST);
    }

    @Test
    void jobBeforeTheWorkdayIsRejected() {
        Case c = new Case();
        c.start = at(MONDAY, 7, 30);
        assertThat(types(c.run())).containsExactly(Type.OUTSIDE_WORKING_HOURS);
    }

    @Test
    void jobThatEndsAfterTheWorkdayIsRejected() {
        Case c = new Case();
        c.start = at(MONDAY, 16, 30);   // would end at 17:30
        assertThat(types(c.run())).containsExactly(Type.OUTSIDE_WORKING_HOURS);
    }

    @Test
    void jobThatEndsExactlyWhenTheWorkdayEndsIsAllowed() {
        Case c = new Case();
        c.start = at(MONDAY, 16, 0);
        assertThat(c.run().isFeasible()).isTrue();
    }

    @Test
    void dayOffIsRejected() {
        Case c = new Case();
        c.start = at(MONDAY.plusDays(5), 10, 0);   // Saturday
        assertThat(types(c.run())).containsExactly(Type.OUTSIDE_WORKING_HOURS);
    }

    @Test
    void absenceIsRejected() {
        Case c = new Case();
        c.absences = List.of(new TimeRange(at(MONDAY, 9, 0), at(MONDAY, 10, 30)));
        assertThat(types(c.run())).containsExactly(Type.ABSENCE);
    }

    @Test
    void overlappingJobIsRejected() {
        Case c = new Case();
        c.others = List.of(new Visit(at(MONDAY, 10, 30), at(MONDAY, 11, 30), CENTER));
        assertThat(types(c.run())).containsExactly(Type.OVERLAP);
    }

    @Test
    void backToBackJobsAtTheSamePlaceAreAllowed() {
        Case c = new Case();
        c.others = List.of(new Visit(at(MONDAY, 9, 0), at(MONDAY, 10, 0), CENTER));
        assertThat(c.run().isFeasible()).isTrue();
    }

    @Test
    void drivingTimeFromThePreviousJobIsRequired() {
        Case c = new Case();
        c.location = FAR;
        c.others = List.of(new Visit(at(MONDAY, 9, 0), at(MONDAY, 10, 0), CENTER));

        c.start = at(MONDAY, 10, 10);                                  // only 10 of the 22 minutes
        assertThat(types(c.run())).containsExactly(Type.TRAVEL_FROM_PREVIOUS);

        c.start = at(MONDAY, 10, 30);                                  // 30 >= 22
        FeasibilityResult ok = c.run();
        assertThat(ok.isFeasible()).isTrue();
        assertThat(ok.travelMinutesBefore()).isEqualTo(22);
    }

    @Test
    void firstJobOfTheDayNeedsTimeToDriveFromHome() {
        Case c = new Case();
        c.location = FAR;

        c.start = at(MONDAY, 8, 0);                                    // the day starts at 08:00 at home
        assertThat(types(c.run())).containsExactly(Type.TRAVEL_FROM_HOME);

        c.start = at(MONDAY, 8, 30);
        assertThat(c.run().isFeasible()).isTrue();
    }

    @Test
    void newJobMustNotMakeTheNextOneLate() {
        Case c = new Case();
        c.others = List.of(new Visit(at(MONDAY, 11, 5), at(MONDAY, 12, 5), FAR));   // ends 11:00 + 22 min needed

        assertThat(types(c.run())).containsExactly(Type.TRAVEL_TO_NEXT);
    }

    @Test
    void jobsOnOtherDaysDoNotAffectTravelChecks() {
        Case c = new Case();
        c.location = FAR;
        c.start = at(MONDAY, 12, 0);
        c.others = List.of(new Visit(at(MONDAY.minusDays(1), 16, 0), at(MONDAY.minusDays(1), 17, 0), CENTER));

        assertThat(c.run().isFeasible()).isTrue();
    }

    @Test
    void lateVisitIsOnlyAWarningNotAViolation() {
        Case c = new Case();
        c.sla = at(MONDAY, 9, 0);                                      // visit starts an hour late
        FeasibilityResult r = c.run();

        assertThat(r.isFeasible()).isTrue();
        assertThat(r.warnings()).singleElement().asString().contains("after the SLA deadline");
    }

    @Test
    void visitOutsidePreferredWindowIsOnlyAWarning() {
        Case c = new Case();
        c.preferredFrom = at(MONDAY, 13, 0);
        c.preferredTo = at(MONDAY, 16, 0);
        FeasibilityResult r = c.run();

        assertThat(r.isFeasible()).isTrue();
        assertThat(r.warnings()).singleElement().asString().contains("preferred time window");
    }

    @Test
    void severalProblemsAreAllReported() {
        Case c = new Case();
        c.active = false;
        c.needs = Set.of("ELECTRICAL");
        assertThat(types(c.run())).containsExactly(Type.TECHNICIAN_INACTIVE, Type.MISSING_SKILL);
    }
}
