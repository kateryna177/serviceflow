package lt.vu.serviceflow.auth;

import static org.assertj.core.api.Assertions.assertThat;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import lt.vu.serviceflow.config.JwtProperties;
import lt.vu.serviceflow.users.AppUser;
import lt.vu.serviceflow.users.Role;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import java.time.temporal.ChronoUnit;

class JwtServiceTest {

    private static final String SECRET = "test-secret-test-secret-test-secret-32b!";
    private static final Instant NOW = Instant.now().truncatedTo(ChronoUnit.SECONDS);

    private final SecretKey key = new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    private final JwtService service = new JwtService(
            new NimbusJwtEncoder(new ImmutableSecret<>(key)),
            new JwtProperties(SECRET, Duration.ofHours(2)),
            Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void issuedTokenCarriesSubjectRoleAndExpiry() {
        AppUser user = new AppUser("dispatcher@example.com", "hash", "Dina Dispatcher", null, Role.DISPATCHER);
        ReflectionTestUtils.setField(user, "id", 42L);

        String token = service.issue(user);

        Jwt jwt = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build().decode(token);
        assertThat(jwt.getSubject()).isEqualTo("42");
        assertThat(jwt.getClaimAsStringList("roles")).containsExactly("DISPATCHER");
        assertThat(jwt.getClaimAsString("email")).isEqualTo("dispatcher@example.com");
        assertThat(jwt.getExpiresAt()).isEqualTo(NOW.plus(Duration.ofHours(2)));
    }
}
