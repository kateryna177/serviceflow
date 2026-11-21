package lt.vu.serviceflow.workorders;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** A new item of the stock. */
public record SparePartRequest(
        @NotBlank @Size(max = 40) String sku,
        @NotBlank @Size(max = 120) String name,
        @Min(0) int stockQty,
        @Min(0) int minStock) {
}
