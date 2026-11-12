package lt.vu.serviceflow.resources;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

@Entity
@Table(name = "technician_skill")
public class TechnicianSkill {

    @EmbeddedId
    private TechnicianSkillId id;

    /** 1 = basic, 2 = confident, 3 = expert. */
    @Column(nullable = false)
    private short level;

    protected TechnicianSkill() {
        // required by JPA
    }

    public TechnicianSkill(Long technicianId, Long skillId, int level) {
        this.id = new TechnicianSkillId(technicianId, skillId);
        this.level = (short) level;
    }

    public TechnicianSkillId getId() { return id; }
    public int getLevel() { return level; }
}
