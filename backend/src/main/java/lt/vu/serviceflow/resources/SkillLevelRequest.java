package lt.vu.serviceflow.resources;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record SkillLevelRequest(@NotNull Long skillId, @Min(1) @Max(3) int level) {
}
