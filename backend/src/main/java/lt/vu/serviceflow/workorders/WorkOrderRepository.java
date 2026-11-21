package lt.vu.serviceflow.workorders;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WorkOrderRepository extends JpaRepository<WorkOrder, Long> {

    Optional<WorkOrder> findByAppointmentId(Long appointmentId);

    List<WorkOrder> findByAppointmentIdIn(Collection<Long> appointmentIds);

    /** Orders in a given status that were completed in a period (both ends included). */
    List<WorkOrder> findByStatusAndCompletedAtBetween(WorkOrderStatus status, Instant from, Instant to);
}
