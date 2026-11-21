package lt.vu.serviceflow.scheduling;

import java.time.Instant;

/** The visit as shown on the request page. */
public record AppointmentSummaryDto(Long id, Long technicianId, String technicianName, Instant startAt,
                                    Instant endAt, int travelMinutesBefore, AppointmentStatus status,
                                    boolean locked, String explanation) {

    public static AppointmentSummaryDto from(Appointment a, String technicianName) {
        return new AppointmentSummaryDto(a.getId(), a.getTechnicianId(), technicianName, a.getStartAt(),
                a.getEndAt(), a.getTravelMinutesBefore(), a.getStatus(), a.isLocked(), a.getExplanation());
    }
}
