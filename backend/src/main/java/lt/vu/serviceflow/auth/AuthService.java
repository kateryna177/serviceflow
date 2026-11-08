package lt.vu.serviceflow.auth;

import java.util.Locale;
import lt.vu.serviceflow.common.EmailAlreadyUsedException;
import lt.vu.serviceflow.users.AppUser;
import lt.vu.serviceflow.users.Role;
import lt.vu.serviceflow.users.UserDto;
import lt.vu.serviceflow.users.UserRepository;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private static final String BAD_CREDENTIALS = "Invalid email or password";

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final JwtService jwt;

    public AuthService(UserRepository users, PasswordEncoder encoder, JwtService jwt) {
        this.users = users;
        this.encoder = encoder;
        this.jwt = jwt;
    }

    /** Public self-registration always creates a CUSTOMER. */
    @Transactional
    public AuthResponse register(RegisterRequest req) {
        String email = normalize(req.email());
        if (users.existsByEmailIgnoreCase(email)) {
            throw new EmailAlreadyUsedException(email);
        }
        AppUser user = new AppUser(email, encoder.encode(req.password()), req.fullName().trim(),
                blankToNull(req.phone()), Role.CUSTOMER);
        users.save(user);
        return new AuthResponse(jwt.issue(user), UserDto.from(user));
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest req) {
        AppUser user = users.findByEmailIgnoreCase(normalize(req.email()))
                .filter(AppUser::isEnabled)
                .orElseThrow(() -> new BadCredentialsException(BAD_CREDENTIALS));
        if (!encoder.matches(req.password(), user.getPasswordHash())) {
            throw new BadCredentialsException(BAD_CREDENTIALS);
        }
        return new AuthResponse(jwt.issue(user), UserDto.from(user));
    }

    private static String normalize(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
