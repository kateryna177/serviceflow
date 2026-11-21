package lt.vu.serviceflow.scheduling.core;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.Map;
import java.util.Optional;

/** Regular weekly working hours; a weekday that is missing from the map is a day off. */
public record WorkSchedule(Map<DayOfWeek, Hours> days) {

    public record Hours(LocalTime start, LocalTime end) {
    }

    public Optional<Hours> forDay(DayOfWeek day) {
        return Optional.ofNullable(days.get(day));
    }
}
