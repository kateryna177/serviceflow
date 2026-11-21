package lt.vu.serviceflow.resources;

import java.time.Instant;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;

/** A technician as the scheduler sees them: plain data, no JPA entities. */
public record TechnicianAvailability(
        Long technicianId,
        boolean active,
        double homeLatitude,
        double homeLongitude,
        Set<String> skillCodes,
        List<Day> workingDays,
        List<Period> absences) {

    /** weekday: 1 = Monday ... 7 = Sunday. */
    public record Day(int weekday, LocalTime start, LocalTime end) {
    }

    public record Period(Instant start, Instant end) {
    }
}
