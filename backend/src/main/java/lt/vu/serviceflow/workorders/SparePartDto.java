package lt.vu.serviceflow.workorders;

public record SparePartDto(Long id, String sku, String name, int stockQty, int minStock, boolean low) {

    public static SparePartDto from(SparePart p) {
        return new SparePartDto(p.getId(), p.getSku(), p.getName(), p.getStockQty(), p.getMinStock(), p.isLow());
    }
}
