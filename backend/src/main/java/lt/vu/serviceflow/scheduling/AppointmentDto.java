package lt.vu.serviceflow.scheduling;

import java.time.Instant;

/** A visit on the dispatcher's schedule board. */
public record AppointmentDto(Long id, Long requestId, String serviceTypeName, String customerName,
                             String addressLine, String city, Long technicianId, String technicianName,
                             Instant startAt, Instant endAt, int travelMinutesBefore,
                             AppointmentStatus status, boolean locked) {
}
