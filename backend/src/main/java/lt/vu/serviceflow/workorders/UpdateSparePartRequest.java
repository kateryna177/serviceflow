package lt.vu.serviceflow.workorders;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** The name and the reorder level can change; the SKU and the stock level cannot (stock changes by movements). */
public record UpdateSparePartRequest(
        @NotBlank @Size(max = 120) String name,
        @Min(0) int minStock) {
}
