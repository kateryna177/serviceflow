package lt.vu.serviceflow.customers;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EquipmentRepository extends JpaRepository<Equipment, Long> {

    List<Equipment> findByCustomerIdOrderByName(Long customerId);
}
