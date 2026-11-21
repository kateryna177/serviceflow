package lt.vu.serviceflow.requests;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ServiceRequestRepository extends JpaRepository<ServiceRequest, Long> {

    List<ServiceRequest> findByCustomerIdOrderByCreatedAtDesc(Long customerId);

    /** The dispatcher queue: most important first, then the earliest SLA deadline. */
    List<ServiceRequest> findAllByOrderByPriorityWeightDescSlaDeadlineAsc();

    List<ServiceRequest> findByStatusInOrderByPriorityWeightDescSlaDeadlineAsc(Collection<RequestStatus> statuses);

    /** Requests created in a period; both ends are included. */
    List<ServiceRequest> findByCreatedAtBetween(Instant from, Instant to);
}
