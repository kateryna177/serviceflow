package lt.vu.serviceflow.catalog;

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
@RequestMapping("/api/admin")
@PreAuthorize("hasRole('ADMIN')")
public class AdminCatalogController {

    private final CatalogService catalog;

    public AdminCatalogController(CatalogService catalog) {
        this.catalog = catalog;
    }

    @GetMapping("/service-types")
    public List<ServiceTypeDto> allServiceTypes() {
        return catalog.listAllServiceTypes();
    }

    @PostMapping("/service-types")
    @ResponseStatus(HttpStatus.CREATED)
    public ServiceTypeDto createServiceType(@Valid @RequestBody ServiceTypeRequest request) {
        return catalog.createServiceType(request);
    }

    @PutMapping("/service-types/{id}")
    public ServiceTypeDto updateServiceType(@PathVariable Long id, @Valid @RequestBody ServiceTypeRequest request) {
        return catalog.updateServiceType(id, request);
    }

    @PostMapping("/skills")
    @ResponseStatus(HttpStatus.CREATED)
    public SkillDto createSkill(@Valid @RequestBody SkillRequest request) {
        return catalog.createSkill(request);
    }
}
