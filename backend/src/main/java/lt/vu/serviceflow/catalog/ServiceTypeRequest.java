package lt.vu.serviceflow.catalog;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Set;

public record ServiceTypeRequest(
        @NotBlank @Size(max = 40)
        @Pattern(regexp = "[A-Z0-9_]+", message = "use uppercase letters, digits and underscore only")
        String code,
        @NotBlank @Size(max = 120) String name,
        @Size(max = 2000) String description,
        @Min(5) @Max(1440) int defaultDurationMin,
        @Min(1) @Max(5) int basePriority,
        @Min(1) @Max(2000) int slaHours,
        Boolean active,
        @NotNull Set<Long> skillIds) {
}
