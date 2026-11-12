package lt.vu.serviceflow.catalog;

import org.springframework.data.jpa.repository.JpaRepository;

public interface SkillRepository extends JpaRepository<Skill, Long> {

    boolean existsByCodeIgnoreCase(String code);
}
