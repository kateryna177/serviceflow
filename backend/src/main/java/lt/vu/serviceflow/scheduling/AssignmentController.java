package lt.vu.serviceflow.scheduling;

import jakarta.validation.Valid;
import java.util.List;
import lt.vu.serviceflow.requests.Actor;
import lt.vu.serviceflow.requests.ServiceRequestDto;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/assignments")
@PreAuthorize("hasAnyRole('DISPATCHER', 'ADMIN')")
public class AssignmentController {

    private final AssignmentService assignments;

    public AssignmentController(AssignmentService assignments) {
        this.assignments = assignments;
    }

    @PostMapping("/check")
    public AssignmentCheckDto check(@Valid @RequestBody AssignRequest request) {
        return assignments.check(request);
    }

    @PostMapping
    public ServiceRequestDto assign(Authentication auth, @Valid @RequestBody AssignRequest request) {
        return assignments.assign(Actor.from(auth), request);
    }

    @DeleteMapping("/{requestId}")
    public ServiceRequestDto unassign(Authentication auth, @PathVariable Long requestId) {
        return assignments.unassign(Actor.from(auth), requestId);
    }

    @GetMapping("/suggestions")
    public List<SuggestionDto> suggestions(@RequestParam Long requestId, @RequestParam Long technicianId) {
        return assignments.suggestions(requestId, technicianId);
    }
}
