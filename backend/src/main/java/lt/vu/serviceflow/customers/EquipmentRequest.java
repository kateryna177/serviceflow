package lt.vu.serviceflow.customers;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record EquipmentRequest(
        @NotBlank @Size(max = 120) String name,
        @Size(max = 60) String equipmentType,
        @Size(max = 120) String model,
        @Size(max = 80) String serialNumber,
        @Size(max = 200) String locationNote) {
}
