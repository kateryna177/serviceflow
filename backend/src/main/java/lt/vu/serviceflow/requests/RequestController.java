package lt.vu.serviceflow.requests;

import jakarta.validation.Valid;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/requests")
public class RequestController {

    private final RequestService requests;

    public RequestController(RequestService requests) {
        this.requests = requests;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('CUSTOMER')")
    public ServiceRequestDto create(Authentication auth, @Valid @RequestBody CreateRequestRequest request) {
        return requests.create(actor(auth), request);
    }

    @GetMapping("/mine")
    @PreAuthorize("hasRole('CUSTOMER')")
    public List<ServiceRequestDto> mine(Authentication auth) {
        return requests.listMine(actor(auth));
    }

    /** Queue for dispatchers: priority first. Optional filter: ?status=NEW&status=UNSCHEDULED */
    @GetMapping
    @PreAuthorize("hasAnyRole('DISPATCHER', 'ADMIN')")
    public List<ServiceRequestDto> queue(@RequestParam(name = "status", required = false) List<RequestStatus> status) {
        Set<RequestStatus> filter = status == null || status.isEmpty() ? Set.of() : EnumSet.copyOf(status);
        return requests.listForStaff(filter);
    }

    @GetMapping("/{id}")
    public ServiceRequestDto get(Authentication auth, @PathVariable Long id) {
        return requests.get(actor(auth), id);
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAnyRole('CUSTOMER', 'DISPATCHER', 'ADMIN')")
    public ServiceRequestDto cancel(Authentication auth, @PathVariable Long id,
                                    @Valid @RequestBody(required = false) CancelRequest body) {
        return requests.cancel(actor(auth), id, body == null ? null : body.reason());
    }

    private static Actor actor(Authentication auth) {
        Jwt jwt = (Jwt) auth.getPrincipal();
        boolean staff = auth.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch(a -> a.equals("ROLE_DISPATCHER") || a.equals("ROLE_ADMIN"));
        return new Actor(Long.valueOf(jwt.getSubject()), staff);
    }
}
