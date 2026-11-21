package lt.vu.serviceflow.workorders;

import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/spare-parts")
public class SparePartController {

    private final SparePartService parts;

    public SparePartController(SparePartService parts) {
        this.parts = parts;
    }

    /** Technicians need the list to choose the parts they used; staff manage it. */
    @GetMapping
    @PreAuthorize("hasAnyRole('TECHNICIAN', 'DISPATCHER', 'ADMIN')")
    public List<SparePartDto> list() {
        return parts.list();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('DISPATCHER', 'ADMIN')")
    public SparePartDto create(@Valid @RequestBody SparePartRequest request) {
        return parts.create(request);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('DISPATCHER', 'ADMIN')")
    public SparePartDto update(@PathVariable Long id, @Valid @RequestBody UpdateSparePartRequest request) {
        return parts.update(id, request);
    }

    @PostMapping("/{id}/restock")
    @PreAuthorize("hasAnyRole('DISPATCHER', 'ADMIN')")
    public SparePartDto restock(@PathVariable Long id, @Valid @RequestBody RestockRequest request) {
        return parts.restock(id, request);
    }
}
