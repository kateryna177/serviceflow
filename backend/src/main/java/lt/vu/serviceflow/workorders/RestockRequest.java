package lt.vu.serviceflow.workorders;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/** Goods received from a supplier. */
public record RestockRequest(@Min(1) @Max(100000) int quantity) {
}
