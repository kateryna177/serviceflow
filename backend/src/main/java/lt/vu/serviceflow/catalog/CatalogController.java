package lt.vu.serviceflow.catalog;

import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Read-only catalog for any signed-in user (customers pick a service from it). */
@RestController
@RequestMapping("/api")
public class CatalogController {

    private final CatalogService catalog;

    public CatalogController(CatalogService catalog) {
        this.catalog = catalog;
    }

    @GetMapping("/skills")
    public List<SkillDto> skills() {
        return catalog.listSkills();
    }

    @GetMapping("/service-types")
    public List<ServiceTypeDto> serviceTypes() {
        return catalog.listActiveServiceTypes();
    }
}
