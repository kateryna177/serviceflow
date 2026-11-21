package lt.vu.serviceflow.workorders;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.util.Objects;

/** Composite primary key of work_order_part: one line per spare part in a work order. */
@Embeddable
public class WorkOrderPartId implements Serializable {

    @Column(name = "work_order_id")
    private Long workOrderId;

    @Column(name = "spare_part_id")
    private Long sparePartId;

    protected WorkOrderPartId() {
        // required by JPA
    }

    public WorkOrderPartId(Long workOrderId, Long sparePartId) {
        this.workOrderId = workOrderId;
        this.sparePartId = sparePartId;
    }

    public Long getWorkOrderId() { return workOrderId; }
    public Long getSparePartId() { return sparePartId; }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof WorkOrderPartId other)) return false;
        return Objects.equals(workOrderId, other.workOrderId) && Objects.equals(sparePartId, other.sparePartId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(workOrderId, sparePartId);
    }
}
