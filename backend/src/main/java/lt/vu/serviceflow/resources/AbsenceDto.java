package lt.vu.serviceflow.resources;

import java.time.Instant;

public record AbsenceDto(Long id, Instant startsAt, Instant endsAt, String reason) {

    static AbsenceDto from(Absence a) {
        return new AbsenceDto(a.getId(), a.getStartsAt(), a.getEndsAt(), a.getReason());
    }
}
