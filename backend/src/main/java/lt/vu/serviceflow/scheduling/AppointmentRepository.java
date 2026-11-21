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

    /** Is the technician already working on a job? Used to allow one job in progress at a time. */
    boolean existsByTechnicianIdAndStatus(Long technicianId, AppointmentStatus status);

    /** Jobs of a technician in one status that started before a moment (for example forgotten in-progress jobs). */
    List<Appointment> findByTechnicianIdAndStatusAndStartAtBeforeOrderByStartAt(
            Long technicianId, AppointmentStatus status, Instant before);
}
