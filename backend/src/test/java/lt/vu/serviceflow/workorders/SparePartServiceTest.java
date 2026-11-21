package lt.vu.serviceflow.workorders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;
import lt.vu.serviceflow.common.ConflictException;
import lt.vu.serviceflow.common.NotFoundException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class SparePartServiceTest {

    @Mock SparePartRepository parts;

    private SparePartService service() {
        return new SparePartService(parts);
    }

    private static SparePart part(long id, int stock, int min) {
        SparePart p = new SparePart("FLT-AC-01", "AC filter", stock, min);
        ReflectionTestUtils.setField(p, "id", id);
        return p;
    }

    @Test
    void listMarksItemsAtOrBelowTheReorderLevel() {
        when(parts.findAllByOrderBySkuAsc()).thenReturn(List.of(part(1, 40, 10), part(2, 10, 10), part(3, 4, 10)));

        List<SparePartDto> list = service().list();

        assertThat(list).extracting(SparePartDto::low).containsExactly(false, true, true);
    }

    @Test
    void createSavesATrimmedItem() {
        when(parts.existsBySkuIgnoreCase("CAP-35UF")).thenReturn(false);
        when(parts.save(any(SparePart.class))).thenAnswer(inv -> inv.getArgument(0));

        SparePartDto dto = service().create(new SparePartRequest(" CAP-35UF ", " Run capacitor ", 25, 5));

        assertThat(dto.sku()).isEqualTo("CAP-35UF");
        assertThat(dto.name()).isEqualTo("Run capacitor");
        assertThat(dto.stockQty()).isEqualTo(25);
    }

    @Test
    void createRejectsADuplicateSku() {
        when(parts.existsBySkuIgnoreCase("FLT-AC-01")).thenReturn(true);

        assertThatThrownBy(() -> service().create(new SparePartRequest("FLT-AC-01", "Other", 1, 1)))
                .isInstanceOf(ConflictException.class);
        verify(parts, never()).save(any());
    }

    @Test
    void restockIncreasesTheStock() {
        SparePart p = part(1, 4, 10);
        when(parts.findById(1L)).thenReturn(Optional.of(p));

        SparePartDto dto = service().restock(1L, new RestockRequest(20));

        assertThat(dto.stockQty()).isEqualTo(24);
        assertThat(dto.low()).isFalse();
    }

    @Test
    void restockOfAnUnknownPartIsNotFound() {
        when(parts.findById(9L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service().restock(9L, new RestockRequest(5))).isInstanceOf(NotFoundException.class);
    }

    @Test
    void updateChangesTheNameAndTheReorderLevelButNotTheStock() {
        SparePart p = part(1, 40, 10);
        when(parts.findById(1L)).thenReturn(Optional.of(p));

        SparePartDto dto = service().update(1L, new UpdateSparePartRequest(" Filter, standard ", 15));

        assertThat(dto.name()).isEqualTo("Filter, standard");
        assertThat(dto.minStock()).isEqualTo(15);
        assertThat(dto.stockQty()).isEqualTo(40);
        verify(parts, never()).save(any());      // the managed entity is saved when the transaction commits
    }
}
