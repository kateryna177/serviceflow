package lt.vu.serviceflow.requests;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import lt.vu.serviceflow.catalog.ServiceType;
import lt.vu.serviceflow.common.ConflictException;

@Entity
@Table(name = "service_request")
public class ServiceRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "customer_id", nullable = false)
    private Long customerId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "service_type_id", nullable = false)
    private ServiceType serviceType;

    @Column(name = "equipment_id")
    private Long equipmentId;

    private String description;

    @Column(name = "address_line", nullable = false)
    private String addressLine;

    @Column(nullable = false)
    private String city;

    @Column(nullable = false)
    private double latitude;

    @Column(nullable = false)
    private double longitude;

    @Column(name = "preferred_from")
    private Instant preferredFrom;

    @Column(name = "preferred_to")
    private Instant preferredTo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Urgency urgency;

    @Column(name = "priority_weight", nullable = false)
    private int priorityWeight;

    @Column(name = "sla_deadline", nullable = false)
    private Instant slaDeadline;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private RequestStatus status = RequestStatus.NEW;

    @Column(name = "cancel_reason")
    private String cancelReason;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected ServiceRequest() {
        // required by JPA
    }

    public ServiceRequest(Long customerId, ServiceType serviceType, Long equipmentId, String description,
                          String addressLine, String city, double latitude, double longitude,
                          Instant preferredFrom, Instant preferredTo, Urgency urgency,
                          int priorityWeight, Instant slaDeadline, Instant now) {
        this.customerId = customerId;
        this.serviceType = serviceType;
        this.equipmentId = equipmentId;
        this.description = description;
        this.addressLine = addressLine;
        this.city = city;
        this.latitude = latitude;
        this.longitude = longitude;
        this.preferredFrom = preferredFrom;
        this.preferredTo = preferredTo;
        this.urgency = urgency;
        this.priorityWeight = priorityWeight;
        this.slaDeadline = slaDeadline;
        this.createdAt = now;
        this.updatedAt = now;
    }

    /** Moves the request to a new status if the life cycle allows it. */
    public void moveTo(RequestStatus next, Instant now) {
        if (!status.canMoveTo(next)) {
            throw new ConflictException("A request in status " + status + " cannot become " + next);
        }
        this.status = next;
        this.updatedAt = now;
    }

    public void cancel(String reason, Instant now) {
        moveTo(RequestStatus.CANCELLED, now);
        this.cancelReason = reason;
    }

    public Long getId() { return id; }
    public Long getCustomerId() { return customerId; }
    public ServiceType getServiceType() { return serviceType; }
    public Long getEquipmentId() { return equipmentId; }
    public String getDescription() { return description; }
    public String getAddressLine() { return addressLine; }
    public String getCity() { return city; }
    public double getLatitude() { return latitude; }
    public double getLongitude() { return longitude; }
    public Instant getPreferredFrom() { return preferredFrom; }
    public Instant getPreferredTo() { return preferredTo; }
    public Urgency getUrgency() { return urgency; }
    public int getPriorityWeight() { return priorityWeight; }
    public Instant getSlaDeadline() { return slaDeadline; }
    public RequestStatus getStatus() { return status; }
    public String getCancelReason() { return cancelReason; }
    public Instant getCreatedAt() { return createdAt; }
}
