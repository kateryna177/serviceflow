package lt.vu.serviceflow.resources;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.List;

/** The complete new set of skills of a technician (replaces the previous one). */
public record SetSkillsRequest(@NotNull List<@Valid SkillLevelRequest> skills) {
}
