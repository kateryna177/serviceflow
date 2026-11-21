package lt.vu.serviceflow.workorders;

import java.time.Instant;
import java.util.List;
import lt.vu.serviceflow.requests.Urgency;

/** One job in the technician's day: everything needed on site, plus the state of the work order. */
public record MyVisitDto(Long workOrderId, Long requestId, String serviceTypeName, String customerName,
                         String customerPhone, String addressLine, String city, double latitude, double longitude,
                         String description, Urgency urgency, Instant slaDeadline, Instant startAt, Instant endAt,
                         int travelMinutesBefore, WorkOrderStatus status, Instant startedAt, Instant completedAt,
                         String workSummary, List<PartUsageDto> parts) {
}
