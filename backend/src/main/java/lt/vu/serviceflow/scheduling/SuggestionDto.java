package lt.vu.serviceflow.scheduling;

import java.time.Instant;
import java.util.List;

/** A free slot that the checker accepts, with the soft warnings that still apply to it. */
public record SuggestionDto(Instant startAt, Instant endAt, long travelMinutesBefore, List<String> warnings) {
}
