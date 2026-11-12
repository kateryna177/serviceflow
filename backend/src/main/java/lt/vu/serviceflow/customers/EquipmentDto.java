package lt.vu.serviceflow.customers;

public record EquipmentDto(Long id, String name, String equipmentType, String model,
                           String serialNumber, String locationNote) {

    static EquipmentDto from(Equipment e) {
        return new EquipmentDto(e.getId(), e.getName(), e.getEquipmentType(), e.getModel(),
                e.getSerialNumber(), e.getLocationNote());
    }
}
