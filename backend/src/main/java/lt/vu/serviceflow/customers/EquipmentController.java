package lt.vu.serviceflow.customers;

import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** A customer's own equipment. */
@RestController
@RequestMapping("/api/equipment")
@PreAuthorize("hasRole('CUSTOMER')")
public class EquipmentController {

    private final CustomerService customers;

    public EquipmentController(CustomerService customers) {
        this.customers = customers;
    }

    @GetMapping("/mine")
    public List<EquipmentDto> mine(@AuthenticationPrincipal Jwt jwt) {
        return customers.listEquipment(Long.valueOf(jwt.getSubject()));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public EquipmentDto add(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody EquipmentRequest request) {
        return customers.addEquipment(Long.valueOf(jwt.getSubject()), request);
    }
}
