package lt.vu.serviceflow.catalog;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.Table;
import java.util.HashSet;
import java.util.Set;

@Entity
@Table(name = "service_type")
public class ServiceType {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String code;

    @Column(nullable = false)
    private String name;

    private String description;

    @Column(name = "default_duration_min", nullable = false)
    private int defaultDurationMin;

    @Column(name = "base_priority", nullable = false)
    private short basePriority;

    @Column(name = "sla_hours", nullable = false)
    private int slaHours;

    @Column(nullable = false)
    private boolean active = true;

    /** Skills a technician must have to perform this service (all of them). */
    @ManyToMany
    @JoinTable(name = "service_type_skill",
            joinColumns = @JoinColumn(name = "service_type_id"),
            inverseJoinColumns = @JoinColumn(name = "skill_id"))
    private Set<Skill> skills = new HashSet<>();

    public void update(String code, String name, String description, int defaultDurationMin,
                       int basePriority, int slaHours, boolean active, Set<Skill> skills) {
        this.code = code;
        this.name = name;
        this.description = description;
        this.defaultDurationMin = defaultDurationMin;
        this.basePriority = (short) basePriority;
        this.slaHours = slaHours;
        this.active = active;
        this.skills = new HashSet<>(skills);
    }

    public Long getId() { return id; }
    public String getCode() { return code; }
    public String getName() { return name; }
    public String getDescription() { return description; }
    public int getDefaultDurationMin() { return defaultDurationMin; }
    public int getBasePriority() { return basePriority; }
    public int getSlaHours() { return slaHours; }
    public boolean isActive() { return active; }
    public Set<Skill> getSkills() { return skills; }
}
