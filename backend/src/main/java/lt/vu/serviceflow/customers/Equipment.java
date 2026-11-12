package lt.vu.serviceflow.customers;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** A piece of equipment that belongs to a customer and is serviced by the company (an "asset"). */
@Entity
@Table(name = "equipment")
public class Equipment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "customer_id", nullable = false)
    private Long customerId;

    @Column(nullable = false)
    private String name;

    @Column(name = "equipment_type")
    private String equipmentType;

    private String model;

    @Column(name = "serial_number")
    private String serialNumber;

    @Column(name = "location_note")
    private String locationNote;

    protected Equipment() {
        // required by JPA
    }

    public Equipment(Long customerId, String name, String equipmentType, String model,
                     String serialNumber, String locationNote) {
        this.customerId = customerId;
        this.name = name;
        this.equipmentType = equipmentType;
        this.model = model;
        this.serialNumber = serialNumber;
        this.locationNote = locationNote;
    }

    public Long getId() { return id; }
    public Long getCustomerId() { return customerId; }
    public String getName() { return name; }
    public String getEquipmentType() { return equipmentType; }
    public String getModel() { return model; }
    public String getSerialNumber() { return serialNumber; }
    public String getLocationNote() { return locationNote; }
}
