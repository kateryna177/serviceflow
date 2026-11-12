package lt.vu.serviceflow.resources;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Technician profile. It shares its key with the user account (technician.user_id = app_user.id). */
@Entity
@Table(name = "technician")
public class Technician {

    @Id
    @Column(name = "user_id")
    private Long userId;

    @Column(name = "home_latitude", nullable = false)
    private double homeLatitude;

    @Column(name = "home_longitude", nullable = false)
    private double homeLongitude;

    @Column(nullable = false)
    private boolean active = true;

    protected Technician() {
        // required by JPA
    }

    public Technician(Long userId, double homeLatitude, double homeLongitude) {
        this.userId = userId;
        this.homeLatitude = homeLatitude;
        this.homeLongitude = homeLongitude;
    }

    public void update(double homeLatitude, double homeLongitude, boolean active) {
        this.homeLatitude = homeLatitude;
        this.homeLongitude = homeLongitude;
        this.active = active;
    }

    public Long getUserId() { return userId; }
    public double getHomeLatitude() { return homeLatitude; }
    public double getHomeLongitude() { return homeLongitude; }
    public boolean isActive() { return active; }
}
