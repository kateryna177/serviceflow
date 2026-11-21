package lt.vu.serviceflow.workorders;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/** What the technician reports when the job is done: a description and the spare parts that were used. */
public record CompleteWorkRequest(
        @NotBlank @Size(max = 2000) String workSummary,
        @Size(max = 50) List<@Valid PartLine> parts) {

    public record PartLine(@NotNull Long sparePartId, @Min(1) @Max(1000) int quantity) {
    }
}
