package lt.vu.serviceflow.catalog;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record SkillRequest(
        @NotBlank @Size(max = 40)
        @Pattern(regexp = "[A-Z0-9_]+", message = "use uppercase letters, digits and underscore only")
        String code,
        @NotBlank @Size(max = 100) String name) {
}
