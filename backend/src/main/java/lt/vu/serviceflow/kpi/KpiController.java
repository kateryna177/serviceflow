package lt.vu.serviceflow.kpi;

import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Key performance indicators for dispatchers and administrators. */
@RestController
@RequestMapping("/api/kpi")
@PreAuthorize("hasAnyRole('DISPATCHER', 'ADMIN')")
public class KpiController {

    private final KpiService kpi;

    public KpiController(KpiService kpi) {
        this.kpi = kpi;
    }

    /** GET /api/kpi?from=2026-11-16&to=2026-11-29 (both optional: 7 days back and 7 days ahead of today). */
    @GetMapping
    public KpiCalculator.Kpi kpi(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return kpi.kpi(from, to);
    }
}
