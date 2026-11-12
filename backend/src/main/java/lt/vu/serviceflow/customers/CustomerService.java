package lt.vu.serviceflow.customers;

import java.util.List;
import lt.vu.serviceflow.common.NotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CustomerService {

    private final CustomerRepository customers;
    private final EquipmentRepository equipment;

    public CustomerService(CustomerRepository customers, EquipmentRepository equipment) {
        this.customers = customers;
        this.equipment = equipment;
    }

    /** Creates the customer profile on first use (self-registered accounts have none yet). */
    @Transactional
    public void ensureProfile(Long userId) {
        if (!customers.existsById(userId)) {
            customers.save(new Customer(userId));
        }
    }

    @Transactional(readOnly = true)
    public List<EquipmentDto> listEquipment(Long userId) {
        return equipment.findByCustomerIdOrderByName(userId).stream().map(EquipmentDto::from).toList();
    }

    @Transactional
    public EquipmentDto addEquipment(Long userId, EquipmentRequest req) {
        ensureProfile(userId);
        Equipment saved = equipment.save(new Equipment(userId, req.name().trim(), blankToNull(req.equipmentType()),
                blankToNull(req.model()), blankToNull(req.serialNumber()), blankToNull(req.locationNote())));
        return EquipmentDto.from(saved);
    }

    /** The equipment must exist and belong to this customer; otherwise it is reported as not found. */
    @Transactional(readOnly = true)
    public Equipment requireOwnedEquipment(Long userId, Long equipmentId) {
        return equipment.findById(equipmentId)
                .filter(e -> e.getCustomerId().equals(userId))
                .orElseThrow(() -> new NotFoundException("Equipment " + equipmentId + " not found"));
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
