package lt.vu.serviceflow.users;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface UserRepository extends JpaRepository<AppUser, Long> {

    Optional<AppUser> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    /** Accounts with the TECHNICIAN role that do not have a technician profile (skills, hours) yet. */
    @Query("""
            select u from AppUser u
            where u.role = lt.vu.serviceflow.users.Role.TECHNICIAN
              and u.id not in (select t.userId from Technician t)
            order by u.fullName
            """)
    List<AppUser> findTechnicianUsersWithoutProfile();
}
