package lt.vu.serviceflow.scheduling;

import jakarta.validation.constraints.NotNull;
import java.time.Instant;

public record AssignRequest(@NotNull Long requestId, @NotNull Long technicianId, @NotNull Instant startAt) {
}
