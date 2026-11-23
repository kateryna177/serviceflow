package lt.vu.serviceflow.experiments;

import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import lt.vu.serviceflow.scheduling.core.AssignmentProposal;
import lt.vu.serviceflow.scheduling.core.ConstructiveScheduler;
import lt.vu.serviceflow.scheduling.core.ConstructiveScheduler.Config;
import lt.vu.serviceflow.scheduling.core.ConstructiveScheduler.Weights;
import lt.vu.serviceflow.scheduling.core.ConstructiveScheduler.Plan;
import lt.vu.serviceflow.scheduling.core.ConstructiveScheduler.PlanRequest;
import lt.vu.serviceflow.scheduling.core.ConstructiveScheduler.PlanTechnician;
import lt.vu.serviceflow.scheduling.core.ConstructiveScheduler.Placement;
import lt.vu.serviceflow.scheduling.core.ConstructiveScheduler.Strategy;
import lt.vu.serviceflow.scheduling.core.FeasibilityChecker;
import lt.vu.serviceflow.scheduling.core.FeasibilityResult;
import lt.vu.serviceflow.scheduling.core.GeoPoint;
import lt.vu.serviceflow.scheduling.core.TravelModel;
import lt.vu.serviceflow.scheduling.core.Visit;
import lt.vu.serviceflow.scheduling.core.WorkSchedule;

/**
 * Experiment of section 5.4: three ways of distributing the same backlog of requests among the same technicians.
 *
 * <ul>
 *   <li>{@code MANUAL} - a simulated dispatcher: requests in the order they arrived, the least loaded qualified
 *       technician, the first free time that suits the customer's window (otherwise the first free time);
 *       no route optimisation.</li>
 *   <li>{@code FCFS} - the planner with the first-come-first-served baseline (earliest possible start).</li>
 *   <li>{@code HEURISTIC} - the planner with priority and SLA ordering and the full cost function.</li>
 * </ul>
 *
 * <p>All three use {@link FeasibilityChecker}, so every plan obeys the same hard constraints; the experiment
 * re-checks this for every produced visit. The input is generated from a seed, so every number can be reproduced.
 *
 * <p>Run: {@code java -cp target/test-classes:target/classes lt.vu.serviceflow.experiments.PlanningExperiment [outDir] [seeds]}
 * (this is not a JUnit test, so {@code mvn verify} does not run it).
 */
public final class PlanningExperiment {

    static final ZoneId ZONE = ZoneId.of("Europe/Vilnius");
    static final TravelModel TRAVEL = new TravelModel(40, 1.3);
    static final int HORIZON_DAYS = 14;
    static final int STEP_MINUTES = 15;
    static final GeoPoint CENTRE = new GeoPoint(55.9349, 23.3137);

    public enum Method { MANUAL, FCFS, HEURISTIC }

    /** Service types as in the reference data (migration V2): code, minutes, base priority, SLA hours, skills, share. */
    record ServiceKind(String code, int minutes, int basePriority, int slaHours, Set<String> skills, double share) {
    }

    static final List<ServiceKind> KINDS = List.of(
            new ServiceKind("AC_INSPECTION", 60, 2, 72, Set.of("HVAC_BASIC"), 0.30),
            new ServiceKind("AC_REPAIR", 120, 4, 24, Set.of("HVAC_BASIC", "REFRIGERANT"), 0.25),
            new ServiceKind("AC_INSTALL", 240, 3, 120, Set.of("HVAC_ADVANCED", "ELECTRICAL"), 0.15),
            new ServiceKind("VENT_CLEANING", 90, 2, 96, Set.of("VENTILATION"), 0.15),
            new ServiceKind("BOILER_SERVICE", 90, 3, 48, Set.of("HEATING"), 0.15));

    /** A generated backlog: the requests, who may serve them and which of them are urgent or emergency. */
    record Scenario(int size, int fleet, long seed, Instant now, List<PlanRequest> requests, Set<Long> urgent,
                    List<PlanTechnician> technicians) {
    }

    record Assignment(long requestId, long technicianId, Instant start, Instant end) {
    }

    /** One run of one method on one scenario. */
    public record Result(Method method, int size, int fleet, long seed, int placed, int unplaced, int slaMetStart,
                         int slaMetCompletion, int urgentTotal, int urgentMetStart, long weightedTardiness,
                         double meanWaitHours, long drivingMinutes, int withWindow, int inWindow,
                         double loadSdHours, double lastVisitDays, int hardViolations, double computeMs) {
    }

    // ------------------------------------------------------------------ data generator

    /** Skill profiles of the technicians; a fleet of any size repeats them in this order. */
    private static final List<Set<String>> PROFILES = List.of(
            Set.of("HVAC_BASIC", "HVAC_ADVANCED", "REFRIGERANT", "ELECTRICAL"),
            Set.of("HVAC_BASIC", "HVAC_ADVANCED", "ELECTRICAL"),
            Set.of("HVAC_BASIC", "REFRIGERANT"),
            Set.of("HVAC_BASIC", "REFRIGERANT", "VENTILATION"),
            Set.of("VENTILATION", "HEATING"),
            Set.of("HEATING", "HVAC_BASIC"));

    /** A fleet of the given size: Monday-Friday 08:00-17:00, homes spread over Siauliai (the same in every run). */
    static List<PlanTechnician> technicians(int count) {
        Map<DayOfWeek, WorkSchedule.Hours> week = new EnumMap<>(DayOfWeek.class);
        for (DayOfWeek d : List.of(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY,
                DayOfWeek.FRIDAY)) {
            week.put(d, new WorkSchedule.Hours(LocalTime.of(8, 0), LocalTime.of(17, 0)));
        }
        WorkSchedule schedule = new WorkSchedule(week);
        Random homes = new Random(7);
        List<PlanTechnician> list = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            GeoPoint home = new GeoPoint(CENTRE.latitude() + (homes.nextDouble() - 0.5) * 0.08,
                    CENTRE.longitude() + (homes.nextDouble() - 0.5) * 0.14);
            list.add(new PlanTechnician(10 + i, "Technician " + (i + 1), true, PROFILES.get(i % PROFILES.size()),
                    home, schedule, List.of(), List.of()));
        }
        return list;
    }

    /**
     * A backlog the morning planner has to distribute. Every request is at most 24 hours old and at most half of
     * its SLA window old, so none has expired before planning starts. 40 % of the customers name a preferred
     * morning or afternoon on one of the next five working days. 80 % of the addresses are in the city, 20 % in
     * the surrounding district.
     */
    static Scenario generate(int size, int fleet, long seed) {
        Random random = new Random(seed * 1_000_003L + size * 31L + fleet);
        LocalDate monday = LocalDate.of(2026, 11, 23);
        Instant now = monday.atTime(8, 0).atZone(ZONE).toInstant();
        List<PlanRequest> requests = new ArrayList<>();
        Set<Long> urgent = new HashSet<>();
        for (int i = 1; i <= size; i++) {
            ServiceKind kind = pickKind(random);
            double u = random.nextDouble();
            int urgencyFactor = u < 0.80 ? 1 : u < 0.95 ? 3 : 9;
            double slaFactor = urgencyFactor == 1 ? 1.0 : urgencyFactor == 3 ? 0.5 : 0.25;
            long slaMinutes = Math.round(kind.slaHours() * 60 * slaFactor);
            long maxAge = Math.min(24 * 60, slaMinutes / 2);
            Instant created = now.minus(Math.round(random.nextDouble() * maxAge), ChronoUnit.MINUTES);
            Instant deadline = created.plus(slaMinutes, ChronoUnit.MINUTES);
            GeoPoint where = random.nextDouble() < 0.8
                    ? new GeoPoint(CENTRE.latitude() + (random.nextDouble() - 0.5) * 0.09,
                            CENTRE.longitude() + (random.nextDouble() - 0.5) * 0.16)
                    : new GeoPoint(CENTRE.latitude() + (random.nextDouble() - 0.5) * 0.30,
                            CENTRE.longitude() + (random.nextDouble() - 0.5) * 0.50);
            Instant from = null;
            Instant to = null;
            if (random.nextDouble() < 0.40) {
                LocalDate day = workingDay(monday, random.nextInt(5));
                boolean morning = random.nextBoolean();
                from = day.atTime(morning ? 8 : 13, 0).atZone(ZONE).toInstant();
                to = day.atTime(morning ? 12 : 17, 0).atZone(ZONE).toInstant();
            }
            requests.add(new PlanRequest(i, created, kind.basePriority() * urgencyFactor, deadline, from, to, where,
                    kind.skills(), Duration.ofMinutes(kind.minutes())));
            if (urgencyFactor > 1) {
                urgent.add((long) i);
            }
        }
        return new Scenario(size, fleet, seed, now, List.copyOf(requests), urgent, technicians(fleet));
    }

    private static ServiceKind pickKind(Random random) {
        double x = random.nextDouble();
        double sum = 0;
        for (ServiceKind k : KINDS) {
            sum += k.share();
            if (x < sum) {
                return k;
            }
        }
        return KINDS.get(KINDS.size() - 1);
    }

    private static LocalDate workingDay(LocalDate from, int offset) {
        LocalDate d = from;
        int left = offset;
        while (true) {
            if (d.getDayOfWeek() != DayOfWeek.SATURDAY && d.getDayOfWeek() != DayOfWeek.SUNDAY) {
                if (left == 0) {
                    return d;
                }
                left--;
            }
            d = d.plusDays(1);
        }
    }

    // ------------------------------------------------------------------ the three methods

    static List<Assignment> viaPlanner(Scenario s, Strategy strategy) {
        Plan plan = ConstructiveScheduler.plan(s.requests(), s.technicians(),
                new Config(s.now(), ZONE, TRAVEL, HORIZON_DAYS, STEP_MINUTES, strategy));
        List<Assignment> out = new ArrayList<>();
        for (Placement p : plan.placements()) {
            out.add(new Assignment(p.requestId(), p.technicianId(), p.start(), p.end()));
        }
        return out;
    }

    /** The simulated dispatcher (see the class comment). */
    static List<Assignment> manual(Scenario s) {
        Map<Long, List<Visit>> visits = new HashMap<>();
        Map<Long, Long> load = new HashMap<>();
        for (PlanTechnician t : s.technicians()) {
            visits.put(t.id(), new ArrayList<>());
            load.put(t.id(), 0L);
        }
        List<PlanRequest> byArrival = new ArrayList<>(s.requests());
        byArrival.sort(Comparator.comparing(PlanRequest::createdAt).thenComparingLong(PlanRequest::id));
        List<Assignment> out = new ArrayList<>();
        for (PlanRequest r : byArrival) {
            List<PlanTechnician> qualified = s.technicians().stream()
                    .filter(t -> t.skills().containsAll(r.requiredSkills()))
                    .sorted(Comparator.comparingLong((PlanTechnician t) -> load.get(t.id()))
                            .thenComparingLong(PlanTechnician::id))
                    .toList();
            for (PlanTechnician t : qualified) {
                Instant start = firstFreeStart(s, r, t, visits.get(t.id()), true);
                if (start == null) {
                    start = firstFreeStart(s, r, t, visits.get(t.id()), false);
                }
                if (start != null) {
                    Instant end = start.plus(r.duration());
                    visits.get(t.id()).add(new Visit(start, end, r.location()));
                    load.merge(t.id(), r.duration().toMinutes(), Long::sum);
                    out.add(new Assignment(r.id(), t.id(), start, end));
                    break;
                }
            }
        }
        return out;
    }

    private static Instant firstFreeStart(Scenario s, PlanRequest r, PlanTechnician t, List<Visit> visits,
                                          boolean insideWindowOnly) {
        LocalDate today = s.now().atZone(ZONE).toLocalDate();
        for (int i = 0; i < HORIZON_DAYS; i++) {
            LocalDate date = today.plusDays(i);
            var hours = t.schedule().forDay(date.getDayOfWeek());
            if (hours.isEmpty()) {
                continue;
            }
            Instant open = date.atTime(hours.get().start()).atZone(ZONE).toInstant();
            Instant close = date.atTime(hours.get().end()).atZone(ZONE).toInstant();
            for (Instant start = open; !start.plus(r.duration()).isAfter(close);
                 start = start.plus(STEP_MINUTES, ChronoUnit.MINUTES)) {
                if (start.isBefore(s.now())) {
                    continue;
                }
                Instant end = start.plus(r.duration());
                if (insideWindowOnly && (r.preferredFrom() == null
                        || start.isBefore(r.preferredFrom()) || end.isAfter(r.preferredTo()))) {
                    continue;
                }
                if (check(s, r, t, visits, start).isFeasible()) {
                    return start;
                }
            }
        }
        return null;
    }

    private static FeasibilityResult check(Scenario s, PlanRequest r, PlanTechnician t, List<Visit> others,
                                           Instant start) {
        return FeasibilityChecker.check(new AssignmentProposal(s.now(), ZONE, t.active(), t.skills(),
                r.requiredSkills(), t.home(), t.schedule(), t.absences(), others, r.location(), start,
                r.duration(), TRAVEL, r.slaDeadline(), r.preferredFrom(), r.preferredTo()));
    }

    // ------------------------------------------------------------------ measuring

    /** All indicators are computed here from the visits alone, in the same way for every method. */
    static Result measure(Method method, Scenario s, List<Assignment> plan, double computeMs) {
        Map<Long, PlanRequest> byId = new HashMap<>();
        s.requests().forEach(r -> byId.put(r.id(), r));
        Map<Long, PlanTechnician> staff = new HashMap<>();
        s.technicians().forEach(t -> staff.put(t.id(), t));

        int slaStart = 0;
        int slaEnd = 0;
        int urgentMet = 0;
        long tardiness = 0;
        long waitMinutes = 0;
        int withWindow = 0;
        int inWindow = 0;
        Instant last = s.now();
        Map<Long, List<Assignment>> perTech = new TreeMap<>();
        for (Assignment a : plan) {
            PlanRequest r = byId.get(a.requestId());
            boolean metStart = !a.start().isAfter(r.slaDeadline());
            if (metStart) {
                slaStart++;
                if (s.urgent().contains(r.id())) {
                    urgentMet++;
                }
            } else {
                tardiness += (long) r.priorityWeight() * Duration.between(r.slaDeadline(), a.start()).toMinutes();
            }
            if (!a.end().isAfter(r.slaDeadline())) {
                slaEnd++;
            }
            waitMinutes += Math.max(0, Duration.between(r.createdAt(), a.start()).toMinutes());
            if (r.preferredFrom() != null) {
                withWindow++;
                if (!a.start().isBefore(r.preferredFrom()) && !a.end().isAfter(r.preferredTo())) {
                    inWindow++;
                }
            }
            if (a.end().isAfter(last)) {
                last = a.end();
            }
            perTech.computeIfAbsent(a.technicianId(), k -> new ArrayList<>()).add(a);
        }

        long driving = 0;
        int violations = 0;
        double[] hours = new double[s.technicians().size()];
        int idx = 0;
        for (PlanTechnician t : s.technicians()) {
            List<Assignment> mine = new ArrayList<>(perTech.getOrDefault(t.id(), List.of()));
            mine.sort(Comparator.comparing(Assignment::start));
            long booked = 0;
            Map<LocalDate, GeoPoint> position = new HashMap<>();
            for (Assignment a : mine) {
                PlanRequest r = byId.get(a.requestId());
                booked += r.duration().toMinutes();
                LocalDate day = a.start().atZone(ZONE).toLocalDate();
                GeoPoint from = position.getOrDefault(day, t.home());
                driving += TRAVEL.minutes(from, r.location());
                position.put(day, r.location());
                // independent re-check against the technician's other visits
                List<Visit> others = new ArrayList<>();
                for (Assignment o : mine) {
                    if (o != a) {
                        others.add(new Visit(o.start(), o.end(), byId.get(o.requestId()).location()));
                    }
                }
                if (!check(s, r, t, others, a.start()).isFeasible()) {
                    violations++;
                }
            }
            hours[idx++] = booked / 60.0;
        }
        double mean = java.util.Arrays.stream(hours).average().orElse(0);
        double var = java.util.Arrays.stream(hours).map(h -> (h - mean) * (h - mean)).average().orElse(0);
        double lastDays = plan.isEmpty() ? 0 : Duration.between(s.now(), last).toMinutes() / (24.0 * 60);
        int placed = plan.size();
        return new Result(method, s.size(), s.fleet(), s.seed(), placed, s.size() - placed, slaStart, slaEnd,
                s.urgent().size(), urgentMet, tardiness, placed == 0 ? 0 : waitMinutes / 60.0 / placed, driving,
                withWindow, inWindow, Math.sqrt(var), lastDays, violations, computeMs);
    }

    static Result run(Method method, Scenario s) {
        long t0 = System.nanoTime();
        List<Assignment> plan = switch (method) {
            case MANUAL -> manual(s);
            case FCFS -> viaPlanner(s, Strategy.FIRST_COME_FIRST_SERVED);
            case HEURISTIC -> viaPlanner(s, Strategy.PRIORITY_SLA);
        };
        double ms = (System.nanoTime() - t0) / 1e6;
        return measure(method, s, plan, ms);
    }

    // ------------------------------------------------------------------ output

    /** The two experiment designs: a fixed fleet with growing load, and a fleet that grows with the load. */
    static final int[][] CONFIGS = {{50, 6}, {100, 6}, {200, 6}, {50, 5}, {100, 10}, {200, 20}};

    public static List<Result> runAll(int[][] configs, int seeds) {
        // warm-up, so that the first measured run is not slower because of class loading
        Scenario warm = generate(50, 6, 0);
        for (Method m : Method.values()) {
            run(m, warm);
        }
        List<Result> results = new ArrayList<>();
        for (int[] c : configs) {
            for (long seed = 1; seed <= seeds; seed++) {
                Scenario s = generate(c[0], c[1], seed);
                for (Method m : Method.values()) {
                    results.add(run(m, s));
                }
            }
        }
        return results;
    }

    private static List<int[]> configsOf(List<Result> results) {
        List<int[]> out = new ArrayList<>();
        for (int[] c : CONFIGS) {
            if (results.stream().anyMatch(r -> r.size() == c[0] && r.fleet() == c[1])) {
                out.add(c);
            }
        }
        return out;
    }

    static void writeRuns(Path file, List<Result> results) throws IOException {
        try (PrintWriter w = new PrintWriter(Files.newBufferedWriter(file, StandardCharsets.UTF_8))) {
            w.println("method,size,technicians,seed,placed,unplaced,sla_met_start,sla_met_completion,urgent_total,"
                    + "urgent_met_start,weighted_tardiness,mean_wait_h,driving_min,with_window,in_window,"
                    + "load_sd_h,last_visit_days,hard_violations,compute_ms");
            for (Result r : results) {
                w.printf(Locale.ROOT, "%s,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%.2f,%d,%d,%d,%.2f,%.2f,%d,%.1f%n",
                        r.method(), r.size(), r.fleet(), r.seed(), r.placed(), r.unplaced(), r.slaMetStart(),
                        r.slaMetCompletion(), r.urgentTotal(), r.urgentMetStart(), r.weightedTardiness(),
                        r.meanWaitHours(), r.drivingMinutes(), r.withWindow(), r.inWindow(), r.loadSdHours(),
                        r.lastVisitDays(), r.hardViolations(), r.computeMs());
            }
        }
    }

    private record Stat(double mean, double sd) {
        static Stat of(List<Double> v) {
            double m = v.stream().mapToDouble(Double::doubleValue).average().orElse(0);
            double var = v.size() < 2 ? 0 : v.stream().mapToDouble(x -> (x - m) * (x - m)).sum() / (v.size() - 1);
            return new Stat(m, Math.sqrt(var));
        }
    }

    private interface Indicator {
        double of(Result r);
    }

    private static final Map<String, Indicator> INDICATORS = new java.util.LinkedHashMap<>();

    static {
        INDICATORS.put("placed_pct", r -> 100.0 * r.placed() / r.size());
        INDICATORS.put("sla_met_pct", r -> 100.0 * r.slaMetStart() / r.size());
        INDICATORS.put("sla_met_completion_pct", r -> 100.0 * r.slaMetCompletion() / r.size());
        INDICATORS.put("urgent_sla_met_pct", r -> r.urgentTotal() == 0 ? 100 : 100.0 * r.urgentMetStart() / r.urgentTotal());
        INDICATORS.put("weighted_tardiness_h", r -> r.weightedTardiness() / 60.0);
        INDICATORS.put("mean_wait_h", Result::meanWaitHours);
        INDICATORS.put("driving_min_per_visit", r -> r.placed() == 0 ? 0 : (double) r.drivingMinutes() / r.placed());
        INDICATORS.put("in_window_pct", r -> r.withWindow() == 0 ? 100 : 100.0 * r.inWindow() / r.withWindow());
        INDICATORS.put("load_sd_h", Result::loadSdHours);
        INDICATORS.put("last_visit_days", Result::lastVisitDays);
        INDICATORS.put("hard_violations", r -> r.hardViolations());
        INDICATORS.put("compute_ms", Result::computeMs);
    }

    static void writeSummary(Path file, List<Result> results) throws IOException {
        try (PrintWriter w = new PrintWriter(Files.newBufferedWriter(file, StandardCharsets.UTF_8))) {
            w.println("size,technicians,method,indicator,mean,sd,runs");
            for (int[] cfg : configsOf(results)) {
                for (Method m : Method.values()) {
                    List<Result> rs = results.stream()
                            .filter(r -> r.size() == cfg[0] && r.fleet() == cfg[1] && r.method() == m).toList();
                    for (var e : INDICATORS.entrySet()) {
                        Stat st = Stat.of(rs.stream().map(r -> e.getValue().of(r)).toList());
                        w.printf(Locale.ROOT, "%d,%d,%s,%s,%.3f,%.3f,%d%n", cfg[0], cfg[1], m, e.getKey(), st.mean(), st.sd(),
                                rs.size());
                    }
                }
            }
        }
    }

    /** How often the heuristic is strictly better / equal / worse than another method, run by run. */
    static void writePaired(Path file, List<Result> results) throws IOException {
        Map<String, Indicator> compared = new java.util.LinkedHashMap<>();
        compared.put("sla_met_pct", INDICATORS.get("sla_met_pct"));
        compared.put("urgent_sla_met_pct", INDICATORS.get("urgent_sla_met_pct"));
        compared.put("weighted_tardiness_h", INDICATORS.get("weighted_tardiness_h"));
        compared.put("driving_min_per_visit", INDICATORS.get("driving_min_per_visit"));
        compared.put("in_window_pct", INDICATORS.get("in_window_pct"));
        Set<String> lowerIsBetter = Set.of("weighted_tardiness_h", "driving_min_per_visit");
        try (PrintWriter w = new PrintWriter(Files.newBufferedWriter(file, StandardCharsets.UTF_8))) {
            w.println("size,technicians,versus,indicator,heuristic_better,equal,heuristic_worse,mean_difference");
            for (int[] cfg : configsOf(results)) {
                for (Method other : List.of(Method.MANUAL, Method.FCFS)) {
                    for (var e : compared.entrySet()) {
                        int better = 0;
                        int equal = 0;
                        int worse = 0;
                        double diffSum = 0;
                        int n = 0;
                        for (Result h : results) {
                            if (h.size() != cfg[0] || h.fleet() != cfg[1] || h.method() != Method.HEURISTIC) {
                                continue;
                            }
                            Result o = results.stream().filter(r -> r.size() == cfg[0] && r.fleet() == cfg[1] && r.seed() == h.seed()
                                    && r.method() == other).findFirst().orElseThrow();
                            double d = e.getValue().of(h) - e.getValue().of(o);
                            diffSum += d;
                            n++;
                            if (Math.abs(d) < 1e-9) {
                                equal++;
                            } else if ((d < 0) == lowerIsBetter.contains(e.getKey())) {
                                better++;
                            } else {
                                worse++;
                            }
                        }
                        w.printf(Locale.ROOT, "%d,%d,%s,%s,%d,%d,%d,%.3f%n", cfg[0], cfg[1], other, e.getKey(), better, equal,
                                worse, diffSum / n);
                    }
                }
            }
        }
    }

    /**
     * One weight is changed at a time while the others keep the values of the heuristic; the ordering of the
     * requests stays the same. Shows what each term of the cost function does.
     */
    static void writeSensitivity(Path file, int[][] configs, int seeds) throws IOException {
        Weights base = Strategy.PRIORITY_SLA.weights();
        Map<String, Weights> variants = new java.util.LinkedHashMap<>();
        variants.put("default (travel 2, window 2880, late 5)", base);
        variants.put("no travel term (travel 0)", new Weights(base.waiting(), 0, base.outsideWindow(), base.slaLate()));
        variants.put("travel 6", new Weights(base.waiting(), 6, base.outsideWindow(), base.slaLate()));
        variants.put("no window penalty (window 0)", new Weights(base.waiting(), base.travel(), 0, base.slaLate()));
        variants.put("window 14400 (10 days of waiting)",
                new Weights(base.waiting(), base.travel(), 14400, base.slaLate()));
        variants.put("no lateness penalty (late 0)", new Weights(base.waiting(), base.travel(), base.outsideWindow(), 0));
        variants.put("late 20", new Weights(base.waiting(), base.travel(), base.outsideWindow(), 20));
        String[] shown = {"sla_met_pct", "urgent_sla_met_pct", "weighted_tardiness_h", "driving_min_per_visit",
                "in_window_pct", "mean_wait_h", "load_sd_h"};
        try (PrintWriter w = new PrintWriter(Files.newBufferedWriter(file, StandardCharsets.UTF_8))) {
            w.println("size,technicians,variant," + String.join(",", shown));
            for (int[] cfg : configs) {
                for (var v : variants.entrySet()) {
                    List<Result> rs = new ArrayList<>();
                    for (long seed = 1; seed <= seeds; seed++) {
                        Scenario sc = generate(cfg[0], cfg[1], seed);
                        Plan plan = ConstructiveScheduler.plan(sc.requests(), sc.technicians(),
                                new Config(sc.now(), ZONE, TRAVEL, HORIZON_DAYS, STEP_MINUTES, Strategy.PRIORITY_SLA),
                                v.getValue());
                        List<Assignment> as = new ArrayList<>();
                        for (Placement p : plan.placements()) {
                            as.add(new Assignment(p.requestId(), p.technicianId(), p.start(), p.end()));
                        }
                        rs.add(measure(Method.HEURISTIC, sc, as, 0));
                    }
                    StringBuilder row = new StringBuilder().append(cfg[0]).append(',').append(cfg[1]).append(",\"").append(v.getKey()).append('"');
                    for (String name : shown) {
                        double mean = Stat.of(rs.stream().map(r -> INDICATORS.get(name).of(r)).toList()).mean();
                        row.append(String.format(Locale.ROOT, ",%.3f", mean));
                    }
                    w.println(row);
                }
            }
        }
    }

    public static void main(String[] args) throws IOException {
        Path out = Path.of(args.length > 0 ? args[0] : "docs/experiments/results");
        int seeds = args.length > 1 ? Integer.parseInt(args[1]) : 30;
        Files.createDirectories(out);
        List<Result> results = runAll(CONFIGS, seeds);
        writeRuns(out.resolve("runs.csv"), results);
        writeSummary(out.resolve("summary.csv"), results);
        writePaired(out.resolve("paired.csv"), results);
        writeSensitivity(out.resolve("sensitivity.csv"), CONFIGS, seeds);
        System.out.println("Wrote " + results.size() + " runs to " + out.toAbsolutePath());
    }
}
