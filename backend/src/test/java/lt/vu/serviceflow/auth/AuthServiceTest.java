package lt.vu.serviceflow.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import lt.vu.serviceflow.common.EmailAlreadyUsedException;
import lt.vu.serviceflow.users.AppUser;
import lt.vu.serviceflow.users.Role;
import lt.vu.serviceflow.users.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock UserRepository users;
    @Mock JwtService jwt;

    private final PasswordEncoder encoder = new BCryptPasswordEncoder(4); // low cost: fast tests

    private AuthService service() {
        return new AuthService(users, encoder, jwt);
    }

    @Test
    void registerCreatesCustomerWithHashedPasswordAndNormalizedEmail() {
        when(users.existsByEmailIgnoreCase("anna@example.com")).thenReturn(false);
        when(users.save(any(AppUser.class))).thenAnswer(inv -> inv.getArgument(0));
        when(jwt.issue(any(AppUser.class))).thenReturn("token");

        AuthResponse response = service().register(
                new RegisterRequest("  Anna@Example.com ", "Secret123!", " Anna ", " "));

        ArgumentCaptor<AppUser> saved = ArgumentCaptor.forClass(AppUser.class);
        verify(users).save(saved.capture());
        assertThat(saved.getValue().getEmail()).isEqualTo("anna@example.com");
        assertThat(saved.getValue().getRole()).isEqualTo(Role.CUSTOMER);
        assertThat(saved.getValue().getPhone()).isNull();
        assertThat(saved.getValue().getPasswordHash()).isNotEqualTo("Secret123!");
        assertThat(encoder.matches("Secret123!", saved.getValue().getPasswordHash())).isTrue();
        assertThat(response.token()).isEqualTo("token");
    }

    @Test
    void registerRejectsDuplicateEmail() {
        when(users.existsByEmailIgnoreCase("anna@example.com")).thenReturn(true);

        assertThatThrownBy(() -> service().register(
                new RegisterRequest("anna@example.com", "Secret123!", "Anna", null)))
                .isInstanceOf(EmailAlreadyUsedException.class);
        verify(users, never()).save(any());
    }

    @Test
    void loginSucceedsWithCorrectPassword() {
        AppUser user = new AppUser("anna@example.com", encoder.encode("Secret123!"), "Anna", null, Role.CUSTOMER);
        when(users.findByEmailIgnoreCase("anna@example.com")).thenReturn(Optional.of(user));
        when(jwt.issue(user)).thenReturn("token");

        assertThat(service().login(new LoginRequest("anna@example.com", "Secret123!")).token())
                .isEqualTo("token");
    }

    @Test
    void loginFailsWithWrongPasswordOrUnknownEmail() {
        AppUser user = new AppUser("anna@example.com", encoder.encode("Secret123!"), "Anna", null, Role.CUSTOMER);
        when(users.findByEmailIgnoreCase("anna@example.com")).thenReturn(Optional.of(user));
        when(users.findByEmailIgnoreCase("nobody@example.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service().login(new LoginRequest("anna@example.com", "wrong")))
                .isInstanceOf(BadCredentialsException.class);
        assertThatThrownBy(() -> service().login(new LoginRequest("nobody@example.com", "whatever")))
                .isInstanceOf(BadCredentialsException.class);
    }

    @Test
    void disabledUserCannotLogIn() {
        AppUser user = new AppUser("anna@example.com", encoder.encode("Secret123!"), "Anna", null, Role.CUSTOMER);
        user.setEnabled(false);
        when(users.findByEmailIgnoreCase("anna@example.com")).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> service().login(new LoginRequest("anna@example.com", "Secret123!")))
                .isInstanceOf(BadCredentialsException.class);
    }
}
