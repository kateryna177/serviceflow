package lt.vu.serviceflow.workorders;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WorkOrderPartRepository extends JpaRepository<WorkOrderPart, WorkOrderPartId> {

    List<WorkOrderPart> findByIdWorkOrderIdIn(Collection<Long> workOrderIds);
}
