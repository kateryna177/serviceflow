package lt.vu.serviceflow.requests;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RequestStatusHistoryRepository extends JpaRepository<RequestStatusHistory, Long> {

    List<RequestStatusHistory> findByRequestIdOrderByChangedAtAscIdAsc(Long requestId);
}
