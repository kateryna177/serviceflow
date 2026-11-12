package lt.vu.serviceflow.resources;

import jakarta.validation.constraints.NotNull;

public record CreateTechnicianRequest(@NotNull Long userId, double homeLatitude, double homeLongitude) {
}
