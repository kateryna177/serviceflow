package lt.vu.serviceflow.scheduling.core;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * Automatic planner (requirement FR-07): a constructive heuristic.
 *
 * <p>Requests are taken one by one in a fixed order (by default the most important first, then the earliest SLA
 * deadline). For each request every qualified technician is searched for the best free slot inside the planning
 * horizon; a slot is accepted only if {@link FeasibilityChecker} reports no hard-constraint violation, so a plan can
 * never break the rules that manual assignment obeys. Among the slots the one with the lowest cost wins, where the
 * cost adds up waiting time, driving time added to the technician's route, a penalty for leaving the customer's
 * preferred window and a penalty for every minute after the SLA deadline. The chosen visit is inserted into the
 * technician's day and the next request sees the updated day.
 *
 * <p>The class is plain Java without a database or a framework and has no random choices, so the same input always
 * gives the same plan (this is what makes the experiments in chapter 5 repeatable).
 */
public final class ConstructiveScheduler {

    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("EEE d MMM HH:mm", Locale.ENGLISH);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH);

    private ConstructiveScheduler() {
    }

    // ------------------------------------------------------------------ model

    /** The cost of a slot is a weighted sum; all weights are per minute except {@code outsideWindow}. */
    public record Weights(double waiting, double travel, double outsideWindow, double slaLate) {
    }

    /** Ordering of the requests and weights of the cost. FIRST_COME_FIRST_SERVED is the baseline for experiments. */
    public enum Strategy {
        PRIORITY_SLA(new Weights(1, 2, 2880, 5)),
        FIRST_COME_FIRST_SERVED(new Weights(1, 0, 0, 0));

        private final Weights weights;

        Strategy(Weights weights) {
            this.weights = weights;
        }

        public Weights weights() {
            return weights;
        }

        Comparator<PlanRequest> order() {
            return switch (this) {
                case PRIORITY_SLA -> Comparator.comparingInt(PlanRequest::priorityWeight).reversed()
                        .thenComparing(PlanRequest::slaDeadline)
                        .thenComparingLong(PlanRequest::id);
                case FIRST_COME_FIRST_SERVED -> Comparator.comparing(PlanRequest::createdAt)
                        .thenComparingLong(PlanRequest::id);
            };
        }
    }

    public record PlanRequest(long id, Instant createdAt, int priorityWeight, Instant slaDeadline,
                              Instant preferredFrom, Instant preferredTo, GeoPoint location,
                              Set<String> requiredSkills, Duration duration) {
    }

    /** A technician with the visits that are already fixed (they are never moved by the planner). */
    public record PlanTechnician(long id, String name, boolean active, Set<String> skills, GeoPoint home,
                                 WorkSchedule schedule, List<TimeRange> absences, List<Visit> fixedVisits) {
    }

    public record Config(Instant now, ZoneId zone, TravelModel travel, int horizonDays, int stepMinutes,
                         Strategy strategy) {
        public Config {
            if (horizonDays < 1 || horizonDays > 60) {
                throw new IllegalArgumentException("The horizon must be between 1 and 60 days");
            }
            if (stepMinutes < 1 || stepMinutes > 120) {
                throw new IllegalArgumentException("The step must be between 1 and 120 minutes");
            }
        }
    }

    public record Placement(long requestId, long technicianId, String technicianName, Instant start, Instant end,
                            long travelMinutesBefore, long addedTravelMinutes, double cost, boolean slaMet,
                            boolean inPreferredWindow, List<String> warnings, String explanation) {
    }

    public enum Reason {
        NO_QUALIFIED_TECHNICIAN,
        NO_FREE_SLOT
    }

    public record Unplaced(long requestId, Reason reason, String message) {
    }

    /**
     * Quality indicators of one plan. {@code addedTravelMinutes} is the increase of the technicians' driving time
     * caused by the new visits, {@code weightedTardinessMinutes} is the sum of priority weight times minutes of start
     * after the SLA deadline.
     */
    public record Metrics(int requests, int placed, int unplaced, int slaMet, int slaMissed,
                          long addedTravelMinutes, long weightedTardinessMinutes, long totalWaitMinutes,
                          int outsideWindow) {
    }

    public record Plan(List<Placement> placements, List<Unplaced> unplaced, Metrics metrics) {
    }

    // ------------------------------------------------------------------ planning

    public static Plan plan(List<PlanRequest> requests, List<PlanTechnician> technicians, Config config) {
        return plan(requests, technicians, config, config.strategy().weights());
    }

    /**
     * Same as {@link #plan(List, List, Config)} but with explicit cost weights instead of the weights of the
     * strategy; the ordering of the requests still comes from the strategy. Used by the experiments of chapter 5
     * to see how sensitive the plan is to the weights.
     */
    public static Plan plan(List<PlanRequest> requests, List<PlanTechnician> technicians, Config config,
                            Weights weights) {
        List<PlanRequest> ordered = new ArrayList<>(requests);
        ordered.sort(config.strategy().order());

        List<PlanTechnician> staff = new ArrayList<>(technicians);
        staff.sort(Comparator.comparingLong(PlanTechnician::id));
        Map<Long, List<Visit>> days = new LinkedHashMap<>();
        for (PlanTechnician t : staff) {
            days.put(t.id(), new ArrayList<>(t.fixedVisits()));
        }

        List<Placement> placements = new ArrayList<>();
        List<Unplaced> unplaced = new ArrayList<>();

        for (PlanRequest request : ordered) {
            List<PlanTechnician> qualified = staff.stream()
                    .filter(t -> t.active() && t.skills().containsAll(request.requiredSkills()))
                    .toList();
            if (qualified.isEmpty()) {
                unplaced.add(new Unplaced(request.id(), Reason.NO_QUALIFIED_TECHNICIAN,
                        "No active technician has all the required skills: "
                                + String.join(", ", new TreeSet<>(request.requiredSkills()))));
                continue;
            }

            Map<Violation.Type, Integer> blockers = new EnumMap<>(Violation.Type.class);
            List<Candidate> options = new ArrayList<>();
            for (PlanTechnician t : qualified) {
                Candidate c = bestSlot(request, t, days.get(t.id()), config, weights, blockers);
                if (c != null) {
                    options.add(c);
                }
            }
            if (options.isEmpty()) {
                unplaced.add(new Unplaced(request.id(), Reason.NO_FREE_SLOT,
                        noSlotMessage(config.horizonDays(), qualified.size(), blockers)));
                continue;
            }

            options.sort(Comparator.comparingDouble(Candidate::cost)
                    .thenComparing(Candidate::start)
                    .thenComparingLong(c -> c.technician().id()));
            Candidate best = options.get(0);
            Candidate runnerUp = options.size() > 1 ? options.get(1) : null;

            days.get(best.technician().id()).add(new Visit(best.start(), best.end(), request.location()));
            placements.add(toPlacement(request, best, runnerUp, config));
        }

        return new Plan(List.copyOf(placements), List.copyOf(unplaced),
                metrics(requests.size(), placements, unplaced.size(), requests));
    }

    // ------------------------------------------------------------------ slot search

    private record Candidate(PlanTechnician technician, Instant start, Instant end, long travelBefore,
                             long addedTravel, double cost, List<String> warnings) {
    }

    /** The cheapest feasible slot of one technician inside the horizon, or null if there is none. */
    private static Candidate bestSlot(PlanRequest r, PlanTechnician t, List<Visit> visits, Config cfg,
                                      Weights w, Map<Violation.Type, Integer> blockers) {
        ZoneId zone = cfg.zone();
        LocalDate today = cfg.now().atZone(zone).toLocalDate();
        Candidate best = null;

        for (int i = 0; i < cfg.horizonDays(); i++) {
            LocalDate date = today.plusDays(i);
            Optional<WorkSchedule.Hours> hours = t.schedule().forDay(date.getDayOfWeek());
            if (hours.isEmpty()) {
                continue;
            }
            for (Instant start : candidateStarts(r, t, visits, cfg, date, hours.get())) {
                double waitCost = w.waiting() * Duration.between(cfg.now(), start).toMinutes();
                if (best != null && waitCost >= best.cost()) {
                    // Candidates come in chronological order and waiting only gets more expensive: nothing later can win.
                    return best;
                }
                FeasibilityResult result = FeasibilityChecker.check(new AssignmentProposal(cfg.now(), zone,
                        t.active(), t.skills(), r.requiredSkills(), t.home(), t.schedule(), t.absences(), visits,
                        r.location(), start, r.duration(), cfg.travel(), r.slaDeadline(),
                        r.preferredFrom(), r.preferredTo()));
                if (!result.isFeasible()) {
                    result.violations().forEach(v -> blockers.merge(v.type(), 1, Integer::sum));
                    continue;
                }
                long added = addedTravel(r, t, visits, cfg, date, start, result);
                boolean outside = outsideWindow(r, start, result.end());
                long late = start.isAfter(r.slaDeadline()) ? Duration.between(r.slaDeadline(), start).toMinutes() : 0;
                double cost = waitCost + w.travel() * added + (outside ? w.outsideWindow() : 0) + w.slaLate() * late;
                if (best == null || cost < best.cost()) {
                    best = new Candidate(t, start, result.end(), result.travelMinutesBefore(), added, cost,
                            result.warnings());
                }
            }
        }
        return best;
    }

    /**
     * Start times worth trying on one day: a regular grid, plus the "tight" times that make the route compact
     * (right after the previous visit, right before the next one, straight from home at the start of the day).
     */
    private static Iterable<Instant> candidateStarts(PlanRequest r, PlanTechnician t, List<Visit> visits, Config cfg,
                                                     LocalDate date, WorkSchedule.Hours hours) {
        ZoneId zone = cfg.zone();
        Instant open = date.atTime(hours.start()).atZone(zone).toInstant();
        Instant close = date.atTime(hours.end()).atZone(zone).toInstant();
        Instant latest = close.minus(r.duration());
        TreeSet<Instant> starts = new TreeSet<>();
        if (latest.isBefore(open)) {
            return starts;
        }
        for (Instant s = open; !s.isAfter(latest); s = s.plus(cfg.stepMinutes(), ChronoUnit.MINUTES)) {
            starts.add(s);
        }
        starts.add(roundUp(open.plus(cfg.travel().minutes(t.home(), r.location()), ChronoUnit.MINUTES)));
        starts.add(roundUp(cfg.now()));
        for (Visit v : visits) {
            if (!v.start().atZone(zone).toLocalDate().equals(date)) {
                continue;
            }
            starts.add(roundUp(v.end().plus(cfg.travel().minutes(v.location(), r.location()), ChronoUnit.MINUTES)));
            starts.add(roundDown(v.start().minus(r.duration())
                    .minus(cfg.travel().minutes(r.location(), v.location()), ChronoUnit.MINUTES)));
        }
        starts.removeIf(s -> s.isBefore(open) || s.isAfter(latest) || s.isBefore(cfg.now()));
        return starts;
    }

    /** Visits start on round times (multiples of 5 minutes): easier to read and to tell the customer. */
    private static final long ROUND_SECONDS = 5 * 60L;

    private static Instant roundUp(Instant t) {
        long seconds = t.getEpochSecond() + (t.getNano() > 0 ? 1 : 0);
        return Instant.ofEpochSecond(Math.floorDiv(seconds + ROUND_SECONDS - 1, ROUND_SECONDS) * ROUND_SECONDS);
    }

    private static Instant roundDown(Instant t) {
        return Instant.ofEpochSecond(Math.floorDiv(t.getEpochSecond(), ROUND_SECONDS) * ROUND_SECONDS);
    }

    /** Driving the new visit adds to the day: to it, from it to the next job, minus the drive it replaces. */
    private static long addedTravel(PlanRequest r, PlanTechnician t, List<Visit> visits, Config cfg, LocalDate date,
                                    Instant start, FeasibilityResult result) {
        Instant end = result.end();
        Visit previous = null;
        Visit next = null;
        for (Visit v : visits) {
            if (!v.start().atZone(cfg.zone()).toLocalDate().equals(date)) {
                continue;
            }
            if (!v.end().isAfter(start)) {
                if (previous == null || v.end().isAfter(previous.end())) {
                    previous = v;
                }
            } else if (!v.start().isBefore(end)) {
                if (next == null || v.start().isBefore(next.start())) {
                    next = v;
                }
            }
        }
        long before = result.travelMinutesBefore();
        long after = 0;
        long replaced = 0;
        if (next != null) {
            after = cfg.travel().minutes(r.location(), next.location());
            replaced = cfg.travel().minutes(previous != null ? previous.location() : t.home(), next.location());
        }
        return Math.max(0, before + after - replaced);
    }

    private static boolean outsideWindow(PlanRequest r, Instant start, Instant end) {
        return (r.preferredFrom() != null && start.isBefore(r.preferredFrom()))
                || (r.preferredTo() != null && end.isAfter(r.preferredTo()));
    }

    // ------------------------------------------------------------------ results

    private static Placement toPlacement(PlanRequest r, Candidate best, Candidate runnerUp, Config cfg) {
        ZoneId zone = cfg.zone();
        boolean slaMet = !best.start().isAfter(r.slaDeadline());
        boolean inWindow = !outsideWindow(r, best.start(), best.end());

        StringBuilder text = new StringBuilder();
        text.append("Priority weight ").append(r.priorityWeight()).append(", SLA deadline ")
                .append(WHEN.format(r.slaDeadline().atZone(zone))).append(". Assigned to ")
                .append(best.technician().name()).append(", ")
                .append(WHEN.format(best.start().atZone(zone))).append("-")
                .append(TIME.format(best.end().atZone(zone)))
                .append(" (driving before the visit ").append(best.travelBefore()).append(" min, ")
                .append(best.addedTravel()).append(" min added to the route; ")
                .append(slaMet ? "SLA met" : "SLA missed")
                .append(inWindow ? "" : "; outside the preferred window").append(").");
        if (runnerUp != null) {
            text.append(" Next best: ").append(runnerUp.technician().name()).append(", ")
                    .append(WHEN.format(runnerUp.start().atZone(zone)))
                    .append(" (cost ").append(Math.round(runnerUp.cost())).append(" against ")
                    .append(Math.round(best.cost())).append(").");
        } else {
            text.append(" No other qualified technician had a free slot.");
        }
        return new Placement(r.id(), best.technician().id(), best.technician().name(), best.start(), best.end(),
                best.travelBefore(), best.addedTravel(), best.cost(), slaMet, inWindow, best.warnings(),
                text.toString());
    }

    private static String noSlotMessage(int horizonDays, int qualifiedCount, Map<Violation.Type, Integer> blockers) {
        String base = "No free slot in the next " + horizonDays + " days for the " + qualifiedCount
                + " qualified technician" + (qualifiedCount == 1 ? "" : "s");
        if (blockers.isEmpty()) {
            return base + ": they have no working time in this period.";
        }
        String top = blockers.entrySet().stream()
                .sorted(Map.Entry.<Violation.Type, Integer>comparingByValue().reversed()
                        .thenComparing(Map.Entry.comparingByKey()))
                .limit(2)
                .map(e -> e.getKey() + " (" + e.getValue() + ")")
                .collect(Collectors.joining(", "));
        return base + ". Most frequent obstacles: " + top + ".";
    }

    private static Metrics metrics(int requestCount, List<Placement> placements, int unplacedCount,
                                   List<PlanRequest> requests) {
        Map<Long, PlanRequest> byId = requests.stream().collect(Collectors.toMap(PlanRequest::id, r -> r));
        int met = 0;
        int missed = 0;
        int outside = 0;
        long added = 0;
        long tardiness = 0;
        long wait = 0;
        for (Placement p : placements) {
            PlanRequest r = byId.get(p.requestId());
            if (p.slaMet()) {
                met++;
            } else {
                missed++;
                tardiness += (long) r.priorityWeight() * Duration.between(r.slaDeadline(), p.start()).toMinutes();
            }
            if (!p.inPreferredWindow()) {
                outside++;
            }
            added += p.addedTravelMinutes();
            wait += Math.max(0, Duration.between(r.createdAt(), p.start()).toMinutes());
        }
        return new Metrics(requestCount, placements.size(), unplacedCount, met, missed, added, tardiness, wait,
                outside);
    }
}
