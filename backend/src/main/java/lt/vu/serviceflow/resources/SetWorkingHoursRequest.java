package lt.vu.serviceflow.resources;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.List;

/** The complete weekly schedule (only working days are listed; replaces the previous one). */
public record SetWorkingHoursRequest(@NotNull List<@Valid WorkingHoursDto> days) {
}
