package lt.vu.serviceflow.resources;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AbsenceRepository extends JpaRepository<Absence, Long> {

    List<Absence> findByTechnicianIdOrderByStartsAt(Long technicianId);
}
