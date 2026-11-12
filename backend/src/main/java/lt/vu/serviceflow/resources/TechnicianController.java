package lt.vu.serviceflow.resources;

import jakarta.validation.Valid;
import java.util.List;
import lt.vu.serviceflow.users.UserDto;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Resource management for dispatchers and administrators. */
@RestController
@RequestMapping("/api/technicians")
@PreAuthorize("hasAnyRole('DISPATCHER', 'ADMIN')")
public class TechnicianController {

    private final TechnicianService technicians;

    public TechnicianController(TechnicianService technicians) {
        this.technicians = technicians;
    }

    @GetMapping
    public List<TechnicianDto> list() {
        return technicians.list();
    }

    @GetMapping("/candidates")
    public List<UserDto> candidates() {
        return technicians.candidates();
    }

    @GetMapping("/{id}")
    public TechnicianDto get(@PathVariable Long id) {
        return technicians.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TechnicianDto create(@Valid @RequestBody CreateTechnicianRequest request) {
        return technicians.create(request);
    }

    @PutMapping("/{id}")
    public TechnicianDto update(@PathVariable Long id, @Valid @RequestBody UpdateTechnicianRequest request) {
        return technicians.update(id, request);
    }

    @PutMapping("/{id}/skills")
    public TechnicianDto setSkills(@PathVariable Long id, @Valid @RequestBody SetSkillsRequest request) {
        return technicians.setSkills(id, request);
    }

    @PutMapping("/{id}/working-hours")
    public TechnicianDto setWorkingHours(@PathVariable Long id, @Valid @RequestBody SetWorkingHoursRequest request) {
        return technicians.setWorkingHours(id, request);
    }

    @PostMapping("/{id}/absences")
    @ResponseStatus(HttpStatus.CREATED)
    public TechnicianDto addAbsence(@PathVariable Long id, @Valid @RequestBody AbsenceRequest request) {
        return technicians.addAbsence(id, request);
    }

    @DeleteMapping("/{id}/absences/{absenceId}")
    public TechnicianDto deleteAbsence(@PathVariable Long id, @PathVariable Long absenceId) {
        return technicians.deleteAbsence(id, absenceId);
    }
}
