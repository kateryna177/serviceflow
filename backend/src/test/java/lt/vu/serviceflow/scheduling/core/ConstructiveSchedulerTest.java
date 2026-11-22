package lt.vu.serviceflow.scheduling.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import lt.vu.serviceflow.scheduling.core.ConstructiveScheduler.Config;
import lt.vu.serviceflow.scheduling.core.ConstructiveScheduler.Placement;
import lt.vu.serviceflow.scheduling.core.ConstructiveScheduler.Plan;
import lt.vu.serviceflow.scheduling.core.ConstructiveScheduler.PlanRequest;
import lt.vu.serviceflow.scheduling.core.ConstructiveScheduler.PlanTechnician;
import lt.vu.serviceflow.scheduling.core.ConstructiveScheduler.Reason;
import lt.vu.serviceflow.scheduling.core.ConstructiveScheduler.Strategy;
import org.junit.jupiter.api.Test;

/**
 * Scenarios of the automatic planner (FR-07). Base case: Monday 16 Nov 2026, "now" is 07:00 local time (Vilnius,
 * UTC+2), technicians work Mon-Fri 08:00-17:00, jobs last 60 minutes. CENTER and FAR are about 22 minutes apart.
 */
class ConstructiveSchedulerTest {

    private static final ZoneId ZONE = ZoneId.of("Europe/Vilnius");
    private static final LocalDate MONDAY = LocalDate.of(2026, 11, 16);
    private static final GeoPoint CENTER = new GeoPoint(55.9349, 23.3137);
    private static final GeoPoint FAR = new GeoPoint(56.0349, 23.3137);
    private static final TravelModel TRAVEL = new TravelModel(40, 1.3);
    private static final Set<String> HVAC = Set.of("HVAC_BASIC");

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

    private static Config config(Instant now, Strategy strategy) {
        return new Config(now, ZONE, TRAVEL, 14, 15, strategy);
    }

    private static Config config() {
        return config(at(MONDAY, 7, 0), Strategy.PRIORITY_SLA);
    }

    private static PlanTechnician tech(long id, String name, GeoPoint home, Set<String> skills,
                                       List<TimeRange> absences, List<Visit> fixed) {
        return new PlanTechnician(id, name, true, skills, home, weekdays(), absences, fixed);
    }

    private static PlanTechnician tech(long id, String name) {
        return tech(id, name, CENTER, HVAC, List.of(), List.of());
    }

    private static PlanRequest request(long id, int weight, Instant sla, GeoPoint where) {
        return new PlanRequest(id, at(MONDAY, 6, 0).plusSeconds(id), weight, sla, null, null, where, HVAC,
                Duration.ofMinutes(60));
    }

    private static Placement placement(Plan plan, long requestId) {
        return plan.placements().stream().filter(p -> p.requestId() == requestId).findFirst().orElseThrow();
    }

    @Test
    void theMoreImportantRequestGetsTheEarlierSlot() {
        PlanRequest low = request(1, 1, at(MONDAY.plusDays(3), 12, 0), CENTER);
        PlanRequest high = request(2, 9, at(MONDAY.plusDays(3), 12, 0), CENTER);

        Plan plan = ConstructiveScheduler.plan(List.of(low, high), List.of(tech(10, "Anna")), config());

        assertThat(placement(plan, 2).start()).isEqualTo(at(MONDAY, 8, 0));
        assertThat(placement(plan, 1).start()).isEqualTo(at(MONDAY, 9, 0));
        assertThat(plan.unplaced()).isEmpty();
    }

    @Test
    void withEqualPriorityTheEarlierDeadlineGoesFirst() {
        PlanRequest later = request(1, 3, at(MONDAY.plusDays(5), 12, 0), CENTER);
        PlanRequest sooner = request(2, 3, at(MONDAY.plusDays(1), 12, 0), CENTER);

        Plan plan = ConstructiveScheduler.plan(List.of(later, sooner), List.of(tech(10, "Anna")), config());

        assertThat(placement(plan, 2).start()).isEqualTo(at(MONDAY, 8, 0));
        assertThat(placement(plan, 1).start()).isEqualTo(at(MONDAY, 9, 0));
    }

    @Test
    void fixedVisitsAreNeverMoved() {
        Visit fixed = new Visit(at(MONDAY, 8, 0), at(MONDAY, 12, 0), CENTER);
        PlanTechnician anna = tech(10, "Anna", CENTER, HVAC, List.of(), List.of(fixed));

        Plan plan = ConstructiveScheduler.plan(List.of(request(1, 3, at(MONDAY.plusDays(2), 12, 0), CENTER)),
                List.of(anna), config());

        assertThat(placement(plan, 1).start()).isEqualTo(at(MONDAY, 12, 0));
    }

    @Test
    void aRequestWithoutQualifiedTechnicianIsReportedWithTheMissingSkills() {
        PlanRequest needsGas = new PlanRequest(1, at(MONDAY, 6, 0), 3, at(MONDAY.plusDays(2), 12, 0), null, null,
                CENTER, Set.of("HVAC_BASIC", "GAS_CERT"), Duration.ofMinutes(60));

        Plan plan = ConstructiveScheduler.plan(List.of(needsGas), List.of(tech(10, "Anna")), config());

        assertThat(plan.placements()).isEmpty();
        assertThat(plan.unplaced()).hasSize(1);
        assertThat(plan.unplaced().get(0).reason()).isEqualTo(Reason.NO_QUALIFIED_TECHNICIAN);
        assertThat(plan.unplaced().get(0).message()).contains("GAS_CERT");
    }

    @Test
    void anInactiveTechnicianGetsNoWork() {
        PlanTechnician inactive = new PlanTechnician(10, "Anna", false, HVAC, CENTER, weekdays(), List.of(), List.of());

        Plan plan = ConstructiveScheduler.plan(List.of(request(1, 3, at(MONDAY.plusDays(2), 12, 0), CENTER)),
                List.of(inactive), config());

        assertThat(plan.unplaced().get(0).reason()).isEqualTo(Reason.NO_QUALIFIED_TECHNICIAN);
    }

    @Test
    void whenEveryDayIsBlockedTheRequestStaysUnscheduledWithAReason() {
        TimeRange vacation = new TimeRange(at(MONDAY, 0, 0), at(MONDAY.plusDays(30), 0, 0));
        PlanTechnician away = tech(10, "Anna", CENTER, HVAC, List.of(vacation), List.of());

        Plan plan = ConstructiveScheduler.plan(List.of(request(1, 3, at(MONDAY.plusDays(2), 12, 0), CENTER)),
                List.of(away), config());

        assertThat(plan.unplaced()).hasSize(1);
        assertThat(plan.unplaced().get(0).reason()).isEqualTo(Reason.NO_FREE_SLOT);
        assertThat(plan.unplaced().get(0).message()).contains("ABSENCE");
    }

    @Test
    void theTechnicianWhoIsCloserIsPreferredWhenBothAreFree() {
        PlanTechnician nearCenter = tech(10, "Anna", CENTER, HVAC, List.of(), List.of());
        PlanTechnician nearFar = tech(11, "Boris", FAR, HVAC, List.of(), List.of());

        Plan plan = ConstructiveScheduler.plan(List.of(request(1, 3, at(MONDAY.plusDays(2), 12, 0), FAR)),
                List.of(nearCenter, nearFar), config());

        Placement p = placement(plan, 1);
        assertThat(p.technicianId()).isEqualTo(11L);
        assertThat(p.start()).isEqualTo(at(MONDAY, 8, 0));
        assertThat(p.explanation()).contains("Boris").contains("Next best: Anna");
    }

    @Test
    void aSecondVisitIsPlacedAsSoonAsThereIsTimeToDriveFromTheFirst() {
        PlanRequest atCenter = request(1, 9, at(MONDAY.plusDays(1), 12, 0), CENTER);
        PlanRequest atFar = request(2, 3, at(MONDAY.plusDays(1), 12, 0), FAR);

        Plan plan = ConstructiveScheduler.plan(List.of(atCenter, atFar), List.of(tech(10, "Anna")), config());

        Placement first = placement(plan, 1);
        Placement second = placement(plan, 2);
        long drive = TRAVEL.minutes(CENTER, FAR);
        Instant earliest = first.end().plus(Duration.ofMinutes(drive));
        assertThat(second.start()).isAfterOrEqualTo(earliest);
        assertThat(second.start()).isBeforeOrEqualTo(earliest.plus(Duration.ofMinutes(4)));   // rounded up to 5 minutes
        assertThat(second.start().getEpochSecond() % 300).isEqualTo(0);
        assertThat(second.travelMinutesBefore()).isEqualTo(drive);
    }

    @Test
    void theCustomersPreferredWindowIsRespectedWhenItIsReachable() {
        Instant from = at(MONDAY.plusDays(1), 10, 0);
        Instant to = at(MONDAY.plusDays(1), 12, 0);
        PlanRequest windowed = new PlanRequest(1, at(MONDAY, 6, 0), 3, at(MONDAY.plusDays(4), 12, 0), from, to,
                CENTER, HVAC, Duration.ofMinutes(60));

        Plan plan = ConstructiveScheduler.plan(List.of(windowed), List.of(tech(10, "Anna")), config());

        Placement p = placement(plan, 1);
        assertThat(p.start()).isEqualTo(from);
        assertThat(p.inPreferredWindow()).isTrue();
    }

    @Test
    void theSlaDeadlineIsASoftGoalAndTheMissIsReported() {
        // The deadline has already passed at 07:30, but the visit is still better than no visit.
        PlanRequest late = request(1, 9, at(MONDAY, 7, 30), CENTER);

        Plan plan = ConstructiveScheduler.plan(List.of(late), List.of(tech(10, "Anna")), config());

        Placement p = placement(plan, 1);
        assertThat(p.slaMet()).isFalse();
        assertThat(p.warnings()).hasSize(1);
        assertThat(plan.metrics().slaMissed()).isEqualTo(1);
        assertThat(plan.metrics().weightedTardinessMinutes()).isEqualTo(9L * 30);
    }

    @Test
    void explicitWeightsReplaceTheWeightsOfTheStrategy() {
        PlanRequest wantsTuesday = new PlanRequest(1, at(MONDAY, 6, 0), 1, at(MONDAY.plusDays(5), 12, 0),
                at(MONDAY.plusDays(1), 9, 0), at(MONDAY.plusDays(1), 11, 0), CENTER, HVAC, Duration.ofMinutes(60));
        List<PlanTechnician> staff = List.of(tech(10, "Anna"));

        Plan byStrategy = ConstructiveScheduler.plan(List.of(wantsTuesday), staff, config());
        Plan noWindowPenalty = ConstructiveScheduler.plan(List.of(wantsTuesday), staff, config(),
                new ConstructiveScheduler.Weights(1, 2, 0, 5));

        assertThat(placement(byStrategy, 1).start()).isEqualTo(at(MONDAY.plusDays(1), 9, 0));
        assertThat(placement(noWindowPenalty, 1).start()).isEqualTo(at(MONDAY, 8, 0));
    }

    @Test
    void theBaselineServesRequestsInTheOrderTheyCameIn() {
        PlanRequest old = new PlanRequest(1, at(MONDAY, 5, 0), 1, at(MONDAY.plusDays(5), 12, 0), null, null, CENTER,
                HVAC, Duration.ofMinutes(60));
        PlanRequest recentUrgent = new PlanRequest(2, at(MONDAY, 6, 0), 9, at(MONDAY.plusDays(1), 12, 0), null, null,
                CENTER, HVAC, Duration.ofMinutes(60));

        Plan plan = ConstructiveScheduler.plan(List.of(recentUrgent, old), List.of(tech(10, "Anna")),
                config(at(MONDAY, 7, 0), Strategy.FIRST_COME_FIRST_SERVED));

        assertThat(placement(plan, 1).start()).isEqualTo(at(MONDAY, 8, 0));
        assertThat(placement(plan, 2).start()).isEqualTo(at(MONDAY, 9, 0));
    }

    @Test
    void aVisitThatDoesNotFitBeforeTheEndOfTheWorkdayMovesToTheNextWorkingDay() {
        Instant fridayLate = at(MONDAY.plusDays(4), 16, 30);

        Plan plan = ConstructiveScheduler.plan(List.of(request(1, 3, at(MONDAY.plusDays(9), 12, 0), CENTER)),
                List.of(tech(10, "Anna")), config(fridayLate, Strategy.PRIORITY_SLA));

        assertThat(placement(plan, 1).start()).isEqualTo(at(MONDAY.plusDays(7), 8, 0));   // Monday 23 Nov
    }

    @Test
    void theSameInputAlwaysGivesTheSamePlan() {
        List<PlanRequest> requests = randomRequests(40, 7);
        List<PlanTechnician> staff = List.of(tech(10, "Anna"), tech(11, "Boris", FAR, HVAC, List.of(), List.of()));

        Plan first = ConstructiveScheduler.plan(requests, staff, config());
        Plan second = ConstructiveScheduler.plan(requests, staff, config());

        assertThat(first).isEqualTo(second);
    }

    @Test
    void everyPlacementPassesTheSameCheckAsManualAssignment() {
        List<PlanRequest> requests = randomRequests(60, 42);
        List<PlanTechnician> staff = List.of(
                tech(10, "Anna"),
                tech(11, "Boris", FAR, HVAC, List.of(), List.of()),
                tech(12, "Vika", CENTER, HVAC, List.of(new TimeRange(at(MONDAY.plusDays(1), 0, 0),
                        at(MONDAY.plusDays(3), 0, 0))), List.of()));

        Plan plan = ConstructiveScheduler.plan(requests, staff, config());

        assertThat(plan.placements().size() + plan.unplaced().size()).isEqualTo(60);
        Map<Long, PlanRequest> byId = new java.util.HashMap<>();
        requests.forEach(r -> byId.put(r.id(), r));
        for (Placement p : plan.placements()) {
            PlanTechnician t = staff.stream().filter(s -> s.id() == p.technicianId()).findFirst().orElseThrow();
            PlanRequest r = byId.get(p.requestId());
            List<Visit> others = new ArrayList<>();
            for (Placement q : plan.placements()) {
                if (q.technicianId() == p.technicianId() && q.requestId() != p.requestId()) {
                    others.add(new Visit(q.start(), q.end(), byId.get(q.requestId()).location()));
                }
            }
            FeasibilityResult check = FeasibilityChecker.check(new AssignmentProposal(config().now(), ZONE, true,
                    t.skills(), r.requiredSkills(), t.home(), t.schedule(), t.absences(), others, r.location(),
                    p.start(), r.duration(), TRAVEL, r.slaDeadline(), null, null));
            assertThat(check.violations()).isEmpty();
        }
    }

    @Test
    void metricsCountPlacedAndUnplacedRequests() {
        PlanRequest ok = request(1, 3, at(MONDAY.plusDays(2), 12, 0), CENTER);
        PlanRequest impossible = new PlanRequest(2, at(MONDAY, 6, 0), 3, at(MONDAY.plusDays(2), 12, 0), null, null,
                CENTER, Set.of("GAS_CERT"), Duration.ofMinutes(60));

        Plan plan = ConstructiveScheduler.plan(List.of(ok, impossible), List.of(tech(10, "Anna")), config());

        assertThat(plan.metrics().requests()).isEqualTo(2);
        assertThat(plan.metrics().placed()).isEqualTo(1);
        assertThat(plan.metrics().unplaced()).isEqualTo(1);
        assertThat(plan.metrics().slaMet()).isEqualTo(1);
    }

    @Test
    void theConfigurationRejectsAbsurdValues() {
        assertThatThrownBy(() -> new Config(at(MONDAY, 7, 0), ZONE, TRAVEL, 0, 15, Strategy.PRIORITY_SLA))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Config(at(MONDAY, 7, 0), ZONE, TRAVEL, 14, 0, Strategy.PRIORITY_SLA))
                .isInstanceOf(IllegalArgumentException.class);
    }

    /** Reproducible pseudo-random requests around the two points; the seed makes the test deterministic. */
    private static List<PlanRequest> randomRequests(int count, long seed) {
        Random random = new Random(seed);
        List<PlanRequest> list = new ArrayList<>();
        int[] weights = {1, 2, 3, 5, 9, 15, 27, 45};
        for (int i = 1; i <= count; i++) {
            GeoPoint where = new GeoPoint(55.90 + random.nextDouble() * 0.12, 23.25 + random.nextDouble() * 0.15);
            int weight = weights[random.nextInt(weights.length)];
            Instant created = at(MONDAY, 0, 0).plusSeconds(i);
            Instant sla = created.plus(Duration.ofHours(8 + random.nextInt(72)));
            list.add(new PlanRequest(i, created, weight, sla, null, null, where, HVAC,
                    Duration.ofMinutes(30 + 15L * random.nextInt(6))));
        }
        return list;
    }
}
