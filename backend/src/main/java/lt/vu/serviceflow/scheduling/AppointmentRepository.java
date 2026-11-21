package lt.vu.serviceflow.scheduling;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AppointmentRepository extends JpaRepository<Appointment, Long> {

    /** The active visit of a request (the database guarantees there is at most one). */
    Optional<Appointment> findByRequestIdAndStatusNot(Long requestId, AppointmentStatus status);

    List<Appointment> findByTechnicianIdAndStatusNotAndStartAtBetweenOrderByStartAt(
            Long technicianId, AppointmentStatus status, Instant from, Instant to);

    List<Appointment> findByStatusNotAndStartAtBetweenOrderByStartAt(AppointmentStatus status, Instant from, Instant to);
}
