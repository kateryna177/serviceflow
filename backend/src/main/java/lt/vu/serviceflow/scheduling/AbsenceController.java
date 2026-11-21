package lt.vu.serviceflow.scheduling;

import jakarta.validation.Valid;
import lt.vu.serviceflow.requests.Actor;
import lt.vu.serviceflow.resources.AbsenceRequest;
import lt.vu.serviceflow.resources.TechnicianDto;
import lt.vu.serviceflow.resources.TechnicianService;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Adding an absence: the absence is saved first (it is a fact whatever happens next), then the visits it breaks are
 * re-planned. The answer carries both, so the dispatcher sees at once what the absence changed.
 */
@RestController
@RequestMapping("/api/technicians")
@PreAuthorize("hasAnyRole('DISPATCHER', 'ADMIN')")
public class AbsenceController {

    /** The technician after the change and what the re-planning did. */
    public record AbsenceResult(TechnicianDto technician, ReplanningService.ReplanReport replan) {
    }

    private final TechnicianService technicians;
    private final ReplanningService replanning;

    public AbsenceController(TechnicianService technicians, ReplanningService replanning) {
        this.technicians = technicians;
        this.replanning = replanning;
    }

    @PostMapping("/{id}/absences")
    @ResponseStatus(HttpStatus.CREATED)
    public AbsenceResult addAbsence(Authentication auth, @PathVariable Long id,
                                    @Valid @RequestBody AbsenceRequest request) {
        TechnicianDto technician = technicians.addAbsence(id, request);
        ReplanningService.ReplanReport report = replanning.onAbsence(Actor.from(auth), id,
                request.startsAt(), request.endsAt());
        return new AbsenceResult(technician, report);
    }
}
