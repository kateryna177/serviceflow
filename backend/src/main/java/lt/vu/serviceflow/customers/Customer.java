package lt.vu.serviceflow.customers;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Customer profile. It shares its key with the user account (customer.user_id = app_user.id). */
@Entity
@Table(name = "customer")
public class Customer {

    @Id
    @Column(name = "user_id")
    private Long userId;

    protected Customer() {
        // required by JPA
    }

    public Customer(Long userId) {
        this.userId = userId;
    }

    public Long getUserId() { return userId; }
}
