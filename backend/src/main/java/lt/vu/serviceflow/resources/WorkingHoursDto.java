package lt.vu.serviceflow.resources;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.LocalTime;

/** Used both in requests and responses. */
public record WorkingHoursDto(
        @Min(1) @Max(7) int weekday,
        @NotNull LocalTime startTime,
        @NotNull LocalTime endTime) {

    static WorkingHoursDto from(WorkingHours w) {
        return new WorkingHoursDto(w.getWeekday(), w.getStartTime(), w.getEndTime());
    }
}
