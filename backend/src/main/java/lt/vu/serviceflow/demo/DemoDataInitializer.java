package lt.vu.serviceflow.demo;

import lt.vu.serviceflow.users.AppUser;
import lt.vu.serviceflow.users.Role;
import lt.vu.serviceflow.users.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Creates one demo account per role when DEMO_DATA=true. DEVELOPMENT ONLY: the password is public.
 * Later sprints extend this into the full demo data generator used for the scheduling experiment.
 */
@Component
@ConditionalOnProperty(name = "app.demo-data", havingValue = "true")
public class DemoDataInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataInitializer.class);
    static final String DEMO_PASSWORD = "Password123!";

    private final UserRepository users;
    private final PasswordEncoder encoder;

    public DemoDataInitializer(UserRepository users, PasswordEncoder encoder) {
        this.users = users;
        this.encoder = encoder;
    }

    @Override
    public void run(ApplicationArguments args) {
        create("admin@serviceflow.test", "Demo Admin", Role.ADMIN);
        create("dispatcher@serviceflow.test", "Demo Dispatcher", Role.DISPATCHER);
        create("technician@serviceflow.test", "Demo Technician", Role.TECHNICIAN);
        create("customer@serviceflow.test", "Demo Customer", Role.CUSTOMER);
    }

    private void create(String email, String name, Role role) {
        if (users.existsByEmailIgnoreCase(email)) {
            return;
        }
        users.save(new AppUser(email, encoder.encode(DEMO_PASSWORD), name, null, role));
        log.warn("Demo account created: {} ({}) - never enable DEMO_DATA in production", email, role);
    }
}
