package lt.vu.serviceflow.workorders;

import java.util.List;
import lt.vu.serviceflow.common.ConflictException;
import lt.vu.serviceflow.common.NotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Management of the spare parts stock (requirement FR-05). Write-offs happen in {@link WorkOrderService}. */
@Service
public class SparePartService {

    private final SparePartRepository parts;

    public SparePartService(SparePartRepository parts) {
        this.parts = parts;
    }

    @Transactional(readOnly = true)
    public List<SparePartDto> list() {
        return parts.findAllByOrderBySkuAsc().stream().map(SparePartDto::from).toList();
    }

    @Transactional
    public SparePartDto create(SparePartRequest req) {
        String sku = req.sku().trim();
        if (parts.existsBySkuIgnoreCase(sku)) {
            throw new ConflictException("A part with SKU " + sku + " already exists");
        }
        return SparePartDto.from(parts.save(new SparePart(sku, req.name().trim(), req.stockQty(), req.minStock())));
    }

    @Transactional
    public SparePartDto update(Long id, UpdateSparePartRequest req) {
        SparePart part = find(id);
        part.update(req.name().trim(), req.minStock());
        return SparePartDto.from(part);
    }

    /** Goods received: increases the stock. */
    @Transactional
    public SparePartDto restock(Long id, RestockRequest req) {
        SparePart part = find(id);
        part.receive(req.quantity());
        return SparePartDto.from(part);
    }

    private SparePart find(Long id) {
        return parts.findById(id).orElseThrow(() -> new NotFoundException("Spare part " + id + " not found"));
    }
}
