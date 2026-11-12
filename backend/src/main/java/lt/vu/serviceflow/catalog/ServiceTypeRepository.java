package lt.vu.serviceflow.catalog;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ServiceTypeRepository extends JpaRepository<ServiceType, Long> {

    List<ServiceType> findByActiveTrueOrderByName();

    List<ServiceType> findAllByOrderByName();

    boolean existsByCodeIgnoreCase(String code);
}
