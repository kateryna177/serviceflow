package lt.vu.serviceflow.customers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import lt.vu.serviceflow.common.NotFoundException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CustomerServiceTest {

    @Mock CustomerRepository customers;
    @Mock EquipmentRepository equipment;

    private CustomerService service() {
        return new CustomerService(customers, equipment);
    }

    @Test
    void ensureProfileCreatesItOnFirstUse() {
        when(customers.existsById(5L)).thenReturn(false);

        service().ensureProfile(5L);

        verify(customers).save(any(Customer.class));
    }

    @Test
    void ensureProfileDoesNothingWhenItExists() {
        when(customers.existsById(5L)).thenReturn(true);

        service().ensureProfile(5L);

        verify(customers, never()).save(any());
    }

    @Test
    void addEquipmentTrimsTextAndDropsBlankFields() {
        when(customers.existsById(5L)).thenReturn(true);
        when(equipment.save(any(Equipment.class))).thenAnswer(inv -> inv.getArgument(0));

        EquipmentDto dto = service().addEquipment(5L, new EquipmentRequest("  Split AC  ", " ", "X-100", "", null));

        ArgumentCaptor<Equipment> saved = ArgumentCaptor.forClass(Equipment.class);
        verify(equipment).save(saved.capture());
        assertThat(saved.getValue().getCustomerId()).isEqualTo(5L);
        assertThat(dto.name()).isEqualTo("Split AC");
        assertThat(dto.equipmentType()).isNull();
        assertThat(dto.model()).isEqualTo("X-100");
        assertThat(dto.serialNumber()).isNull();
    }

    @Test
    void equipmentOfAnotherCustomerIsReportedAsNotFound() {
        Equipment foreign = new Equipment(6L, "Boiler", null, null, null, null);
        when(equipment.findById(77L)).thenReturn(Optional.of(foreign));

        assertThatThrownBy(() -> service().requireOwnedEquipment(5L, 77L)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void ownEquipmentIsReturned() {
        Equipment own = new Equipment(5L, "Boiler", null, null, null, null);
        when(equipment.findById(77L)).thenReturn(Optional.of(own));

        assertThat(service().requireOwnedEquipment(5L, 77L).getName()).isEqualTo("Boiler");
    }
}
