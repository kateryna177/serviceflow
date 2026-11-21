package lt.vu.serviceflow.workorders;

/** A spare part used in a work order. */
public record PartUsageDto(Long sparePartId, String sku, String name, int quantity) {
}
