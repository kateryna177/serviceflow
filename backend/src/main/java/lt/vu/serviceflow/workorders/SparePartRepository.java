package lt.vu.serviceflow.workorders;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SparePartRepository extends JpaRepository<SparePart, Long> {

    boolean existsBySkuIgnoreCase(String sku);

    List<SparePart> findAllByOrderBySkuAsc();

    /**
     * Atomic write-off: the condition and the update are one SQL statement, so two technicians completing
     * orders at the same moment cannot take the same last item. Returns 0 when there is not enough stock.
     */
    @Modifying(flushAutomatically = true)
    @Query("update SparePart p set p.stockQty = p.stockQty - :quantity where p.id = :id and p.stockQty >= :quantity")
    int writeOff(@Param("id") Long id, @Param("quantity") int quantity);
}
