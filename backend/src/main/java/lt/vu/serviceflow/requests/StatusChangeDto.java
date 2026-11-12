package lt.vu.serviceflow.requests;

import java.time.Instant;

public record StatusChangeDto(RequestStatus from, RequestStatus to, Long changedBy, Instant changedAt, String comment) {

    static StatusChangeDto from(RequestStatusHistory h) {
        return new StatusChangeDto(h.getFromStatus(), h.getToStatus(), h.getChangedBy(), h.getChangedAt(), h.getComment());
    }
}
