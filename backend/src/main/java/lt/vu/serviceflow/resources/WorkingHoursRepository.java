package lt.vu.serviceflow.resources;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WorkingHoursRepository extends JpaRepository<WorkingHours, Long> {

    List<WorkingHours> findByTechnicianIdOrderByWeekday(Long technicianId);

    void deleteByTechnicianId(Long technicianId);
}
