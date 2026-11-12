package lt.vu.serviceflow.resources;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TechnicianSkillRepository extends JpaRepository<TechnicianSkill, TechnicianSkillId> {

    List<TechnicianSkill> findByIdTechnicianId(Long technicianId);

    void deleteByIdTechnicianId(Long technicianId);
}
