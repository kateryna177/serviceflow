package lt.vu.serviceflow.users;

import java.util.List;
import java.util.Locale;
import lt.vu.serviceflow.common.BadRequestException;
import lt.vu.serviceflow.common.EmailAlreadyUsedException;
import lt.vu.serviceflow.common.NotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {

    private final UserRepository users;
    private final PasswordEncoder encoder;

    public UserService(UserRepository users, PasswordEncoder encoder) {
        this.users = users;
        this.encoder = encoder;
    }

    @Transactional(readOnly = true)
    public UserDto getById(Long id) {
        return users.findById(id).map(UserDto::from)
                .orElseThrow(() -> new NotFoundException("User " + id + " not found"));
    }

    @Transactional(readOnly = true)
    public List<UserDto> listAll() {
        return users.findAll().stream().map(UserDto::from).toList();
    }

    /** Staff accounts (dispatcher, technician, admin) are created only by an administrator. */
    @Transactional
    public UserDto createStaff(CreateStaffUserRequest req) {
        if (req.role() == Role.CUSTOMER) {
            throw new BadRequestException("Customers register themselves; use a staff role here");
        }
        String email = req.email().trim().toLowerCase(Locale.ROOT);
        if (users.existsByEmailIgnoreCase(email)) {
            throw new EmailAlreadyUsedException(email);
        }
        AppUser user = new AppUser(email, encoder.encode(req.password()), req.fullName().trim(),
                blankToNull(req.phone()), req.role());
        return UserDto.from(users.save(user));
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
