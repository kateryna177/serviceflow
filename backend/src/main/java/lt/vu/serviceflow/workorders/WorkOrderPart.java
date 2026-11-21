package lt.vu.serviceflow.workorders;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/** A spare part used in a work order. The stock was written off when the order was completed. */
@Entity
@Table(name = "work_order_part")
public class WorkOrderPart {

    @EmbeddedId
    private WorkOrderPartId id;

    @Column(nullable = false)
    private int quantity;

    protected WorkOrderPart() {
        // required by JPA
    }

    public WorkOrderPart(Long workOrderId, Long sparePartId, int quantity) {
        this.id = new WorkOrderPartId(workOrderId, sparePartId);
        this.quantity = quantity;
    }

    public WorkOrderPartId getId() { return id; }
    public int getQuantity() { return quantity; }
}
