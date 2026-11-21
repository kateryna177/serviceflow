package lt.vu.serviceflow.scheduling;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "system_setting")
public class SystemSetting {

    @Id
    @Column(name = "key")
    private String key;

    @Column(name = "value", nullable = false)
    private String value;

    private String description;

    protected SystemSetting() {
        // required by JPA
    }

    public String getKey() { return key; }
    public String getValue() { return value; }
    public String getDescription() { return description; }
}
