package lt.vu.serviceflow.requests;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;

public record CreateRequestRequest(
        @NotNull Long serviceTypeId,
        Long equipmentId,
        @Size(max = 2000) String description,
        @NotBlank @Size(max = 200) String addressLine,
        @NotBlank @Size(max = 100) String city,
        double latitude,
        double longitude,
        Instant preferredFrom,
        Instant preferredTo,
        @NotNull Urgency urgency) {
}
