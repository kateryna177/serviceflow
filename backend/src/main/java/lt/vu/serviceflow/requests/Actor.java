package lt.vu.serviceflow.requests;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

/** Who is making the call: the user id and whether the user is staff (dispatcher or administrator). */
public record Actor(Long userId, boolean staff) {

    /** Builds the actor from the authenticated JWT of the current request. */
    public static Actor from(Authentication auth) {
        Jwt jwt = (Jwt) auth.getPrincipal();
        boolean staff = auth.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch(a -> a.equals("ROLE_DISPATCHER") || a.equals("ROLE_ADMIN"));
        return new Actor(Long.valueOf(jwt.getSubject()), staff);
    }
}
