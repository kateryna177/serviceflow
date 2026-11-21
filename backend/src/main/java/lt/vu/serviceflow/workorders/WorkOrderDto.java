package lt.vu.serviceflow.workorders;

import java.time.Instant;
import java.util.List;

/** The work order as shown on the request page. */
public record WorkOrderDto(Long id, WorkOrderStatus status, Instant startedAt, Instant completedAt,
                           String workSummary, List<PartUsageDto> parts) {
}
