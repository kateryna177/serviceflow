package lt.vu.serviceflow.kpi;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lt.vu.serviceflow.requests.RequestStatus;
import lt.vu.serviceflow.scheduling.core.TimeRange;
import lt.vu.serviceflow.scheduling.core.WorkSchedule;

/**
 * The key performance indicators of the dispatcher page, calculated from plain facts. The class does not read the
 * database and does not look at the clock: the caller hands over everything, so every figure can be checked by hand
 * in a test (and explained in the thesis).
 *
 * <p>Definitions:
 * <ul>
 *   <li><b>SLA share</b>: of the requests completed in the period, the part that was completed before its SLA
 *       deadline.</li>
 *   <li><b>Planned late</b>: visits not finished yet that are planned to end after the SLA deadline of their request.</li>
 *   <li><b>Overdue</b>: requests still waiting for a visit (new or unscheduled) whose SLA deadline has passed.</li>
 *   <li><b>Work minutes</b>: length of the visits that start in the period; <b>driving minutes</b>: the travel before
 *       those visits.</li>
 *   <li><b>Available minutes</b>: working hours of an active technician in the period, minus absences.</li>
 *   <li><b>Utilization</b>: (work + driving) / available. Above 100% means the technician is booked beyond the working
 *       hours, which the dispatcher should look at.</li>
 *   <li><b>Average wait</b>: from the moment the request was created to the start of its visit.</li>
 * </ul>
 */
public final class KpiCalculator {

    private KpiCalculator() {
    }

    // ------------------------------------------------------------------ input

    /** A request completed in the period. */
    public record CompletedRequest(Instant completedAt, Instant slaDeadline) {
    }

    /** A request that is still waiting for a visit. */
    public record OpenRequest(Instant slaDeadline) {
    }

    /** A visit that starts in the period (not cancelled). */
    public record PlannedVisit(Long technicianId, Instant start, Instant end, int travelMinutes,
                               Instant requestCreatedAt, Instant slaDeadline, boolean finished) {
    }

    public record TechnicianFact(Long id, String name, boolean active, WorkSchedule schedule,
                                 List<TimeRange> absences) {
    }

    /** Period: whole days from..to, both included, in the business time zone. */
    public record Input(LocalDate from, LocalDate to, ZoneId zone, Instant now,
                        List<RequestStatus> createdInPeriod, List<CompletedRequest> completed,
                        List<OpenRequest> open, List<PlannedVisit> visits, List<TechnicianFact> technicians) {
    }

    // ------------------------------------------------------------------ output

    public record Requests(int created, Map<RequestStatus, Integer> byStatus) {
    }

    /** share is a percentage, or null when nothing was completed in the period. */
    public record Sla(int completed, int completedInSla, Double share, int plannedLate, int overdue) {
    }

    public record Workload(int visits, long workMinutes, long drivingMinutes, long availableMinutes,
                           Double utilizationPercent, Double averageWaitHours) {
    }

    public record TechnicianLoad(Long id, String name, boolean active, int visits, long workMinutes,
                                 long drivingMinutes, long availableMinutes, Double utilizationPercent) {
    }

    public record Kpi(LocalDate from, LocalDate to, Requests requests, Sla sla, Workload workload,
                      List<TechnicianLoad> technicians) {
    }

    // ------------------------------------------------------------------ calculation

    public static Kpi calculate(Input in) {
        Map<RequestStatus, Integer> byStatus = new LinkedHashMap<>();
        for (RequestStatus s : RequestStatus.values()) {
            byStatus.put(s, 0);
        }
        in.createdInPeriod().forEach(s -> byStatus.merge(s, 1, Integer::sum));
        Requests requests = new Requests(in.createdInPeriod().size(), byStatus);

        int inSla = (int) in.completed().stream().filter(c -> !c.completedAt().isAfter(c.slaDeadline())).count();
        int plannedLate = (int) in.visits().stream()
                .filter(v -> !v.finished() && v.end().isAfter(v.slaDeadline())).count();
        int overdue = (int) in.open().stream().filter(o -> o.slaDeadline().isBefore(in.now())).count();
        Sla sla = new Sla(in.completed().size(), inSla, percent(inSla, in.completed().size()), plannedLate, overdue);

        List<TechnicianLoad> loads = new ArrayList<>();
        long usedByActive = 0;
        long available = 0;
        for (TechnicianFact t : in.technicians()) {
            long work = 0;
            long driving = 0;
            int visits = 0;
            for (PlannedVisit v : in.visits()) {
                if (v.technicianId().equals(t.id())) {
                    visits++;
                    work += Duration.between(v.start(), v.end()).toMinutes();
                    driving += v.travelMinutes();
                }
            }
            long availableMinutes = t.active() ? availableMinutes(t, in.from(), in.to(), in.zone()) : 0;
            loads.add(new TechnicianLoad(t.id(), t.name(), t.active(), visits, work, driving, availableMinutes,
                    percent(work + driving, availableMinutes)));
            if (availableMinutes > 0) {
                usedByActive += work + driving;
                available += availableMinutes;
            }
        }
        loads.sort(Comparator.comparing(TechnicianLoad::name, String.CASE_INSENSITIVE_ORDER));

        long work = in.visits().stream().mapToLong(v -> Duration.between(v.start(), v.end()).toMinutes()).sum();
        long driving = in.visits().stream().mapToLong(PlannedVisit::travelMinutes).sum();
        Double wait = in.visits().isEmpty() ? null : round1(in.visits().stream()
                .mapToDouble(v -> Duration.between(v.requestCreatedAt(), v.start()).toMinutes() / 60.0)
                .average().orElse(0));
        Workload workload = new Workload(in.visits().size(), work, driving, available, percent(usedByActive, available),
                wait);
        return new Kpi(in.from(), in.to(), requests, sla, workload, loads);
    }

    /** Working time of a technician in the days from..to (inclusive), without the time of absences. */
    static long availableMinutes(TechnicianFact t, LocalDate from, LocalDate to, ZoneId zone) {
        long total = 0;
        for (LocalDate day = from; !day.isAfter(to); day = day.plusDays(1)) {
            DayOfWeek weekday = day.getDayOfWeek();
            var hours = t.schedule().forDay(weekday);
            if (hours.isEmpty()) {
                continue;
            }
            Instant start = day.atTime(hours.get().start()).atZone(zone).toInstant();
            Instant end = day.atTime(hours.get().end()).atZone(zone).toInstant();
            if (!end.isAfter(start)) {
                continue;
            }
            total += Duration.between(start, end).toMinutes() - absentMinutes(t.absences(), start, end);
        }
        return Math.max(total, 0);
    }

    /** Minutes of [start, end) covered by the absences; overlapping absences are counted once. */
    private static long absentMinutes(List<TimeRange> absences, Instant start, Instant end) {
        List<TimeRange> clipped = new ArrayList<>();
        for (TimeRange a : absences) {
            if (a.overlaps(start, end)) {
                clipped.add(new TimeRange(a.start().isBefore(start) ? start : a.start(), a.end().isAfter(end) ? end : a.end()));
            }
        }
        clipped.sort(Comparator.comparing(TimeRange::start));
        long minutes = 0;
        Instant coveredUntil = null;
        for (TimeRange r : clipped) {
            Instant from = coveredUntil != null && coveredUntil.isAfter(r.start()) ? coveredUntil : r.start();
            if (r.end().isAfter(from)) {
                minutes += Duration.between(from, r.end()).toMinutes();
                coveredUntil = r.end();
            }
        }
        return minutes;
    }

    private static Double percent(long part, long whole) {
        return whole <= 0 ? null : round1(part * 100.0 / whole);
    }

    private static double round1(double value) {
        return Math.round(value * 10.0) / 10.0;
    }
}
