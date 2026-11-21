package lt.vu.serviceflow.workorders;

import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import lt.vu.serviceflow.requests.Actor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** The technician's side: the jobs of a day, starting a job and completing it. */
@RestController
@RequestMapping("/api")
@PreAuthorize("hasRole('TECHNICIAN')")
public class WorkOrderController {

    private final WorkOrderService workOrders;

    public WorkOrderController(WorkOrderService workOrders) {
        this.workOrders = workOrders;
    }

    /** GET /api/my-work?date=2026-11-23 (the date is optional and defaults to today). */
    @GetMapping("/my-work")
    public List<MyVisitDto> myWork(Authentication auth,
                                   @RequestParam(required = false)
                                   @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return workOrders.myDay(Actor.from(auth), date);
    }

    @PostMapping("/work-orders/{id}/start")
    public MyVisitDto start(Authentication auth, @PathVariable Long id) {
        return workOrders.start(Actor.from(auth), id);
    }

    @PostMapping("/work-orders/{id}/complete")
    public MyVisitDto complete(Authentication auth, @PathVariable Long id,
                               @Valid @RequestBody CompleteWorkRequest request) {
        return workOrders.complete(Actor.from(auth), id, request);
    }
}
