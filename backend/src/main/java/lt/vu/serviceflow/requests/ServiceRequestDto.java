package lt.vu.serviceflow.requests;

import java.time.Instant;
import java.util.List;
import lt.vu.serviceflow.scheduling.AppointmentSummaryDto;
import lt.vu.serviceflow.workorders.WorkOrderDto;

/** A request as returned by the API. The history is filled only when a single request is fetched. */
public record ServiceRequestDto(
        Long id,
        Long customerId,
        String customerName,
        Long serviceTypeId,
        String serviceTypeCode,
        String serviceTypeName,
        Long equipmentId,
        String description,
        String addressLine,
        String city,
        double latitude,
        double longitude,
        Instant preferredFrom,
        Instant preferredTo,
        Urgency urgency,
        int priorityWeight,
        Instant slaDeadline,
        RequestStatus status,
        String cancelReason,
        Instant createdAt,
        List<StatusChangeDto> history,
        AppointmentSummaryDto appointment,
        WorkOrderDto workOrder) {
}
