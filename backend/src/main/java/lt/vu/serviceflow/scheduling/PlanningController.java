package lt.vu.serviceflow.scheduling;

import jakarta.validation.Valid;
import lt.vu.serviceflow.requests.Actor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Automatic planning for dispatchers and administrators. */
@RestController
@RequestMapping("/api/planning")
@PreAuthorize("hasAnyRole('DISPATCHER', 'ADMIN')")
public class PlanningController {

    private final PlanningService planning;

    public PlanningController(PlanningService planning) {
        this.planning = planning;
    }

    /** Shows what the planner would do. Nothing is saved. */
    @PostMapping("/preview")
    public PlanDto preview(@Valid @RequestBody(required = false) PlanCommand command) {
        return planning.preview(command);
    }

    /** Plans all open requests and saves the visits. */
    @PostMapping("/run")
    public PlanDto run(Authentication auth, @Valid @RequestBody(required = false) PlanCommand command) {
        return planning.run(Actor.from(auth), command);
    }
}
