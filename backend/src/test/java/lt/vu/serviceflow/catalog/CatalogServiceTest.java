package lt.vu.serviceflow.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Set;
import lt.vu.serviceflow.common.BadRequestException;
import lt.vu.serviceflow.common.ConflictException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class CatalogServiceTest {

    @Mock SkillRepository skills;
    @Mock ServiceTypeRepository serviceTypes;

    private CatalogService service() {
        return new CatalogService(skills, serviceTypes);
    }

    private static ServiceTypeRequest request(String code, Set<Long> skillIds) {
        return new ServiceTypeRequest(code, "Air conditioner repair", " Fault diagnostics ", 120, 4, 24, true, skillIds);
    }

    private static Skill skill(long id, String code) {
        Skill s = new Skill(code, code.toLowerCase());
        ReflectionTestUtils.setField(s, "id", id);
        return s;
    }

    @Test
    void createServiceTypeAttachesSkillsAndNormalizesText() {
        when(serviceTypes.existsByCodeIgnoreCase("AC_REPAIR")).thenReturn(false);
        when(skills.findAllById(Set.of(1L, 2L))).thenReturn(List.of(skill(1, "HVAC_BASIC"), skill(2, "REFRIGERANT")));
        when(serviceTypes.save(any(ServiceType.class))).thenAnswer(inv -> inv.getArgument(0));

        ServiceTypeDto dto = service().createServiceType(request("AC_REPAIR", Set.of(1L, 2L)));

        assertThat(dto.code()).isEqualTo("AC_REPAIR");
        assertThat(dto.description()).isEqualTo("Fault diagnostics");
        assertThat(dto.active()).isTrue();
        assertThat(dto.skills()).extracting(SkillDto::code).containsExactly("HVAC_BASIC", "REFRIGERANT");
    }

    @Test
    void createServiceTypeRejectsDuplicateCode() {
        when(serviceTypes.existsByCodeIgnoreCase("AC_REPAIR")).thenReturn(true);

        assertThatThrownBy(() -> service().createServiceType(request("AC_REPAIR", Set.of())))
                .isInstanceOf(ConflictException.class);
        verify(serviceTypes, never()).save(any());
    }

    @Test
    void createServiceTypeRejectsUnknownSkill() {
        when(serviceTypes.existsByCodeIgnoreCase("AC_REPAIR")).thenReturn(false);
        when(skills.findAllById(Set.of(1L, 99L))).thenReturn(List.of(skill(1, "HVAC_BASIC")));

        assertThatThrownBy(() -> service().createServiceType(request("AC_REPAIR", Set.of(1L, 99L))))
                .isInstanceOf(BadRequestException.class);
        verify(serviceTypes, never()).save(any());
    }

    @Test
    void createSkillRejectsDuplicateCode() {
        when(skills.existsByCodeIgnoreCase("ELECTRICAL")).thenReturn(true);

        assertThatThrownBy(() -> service().createSkill(new SkillRequest("ELECTRICAL", "Electrical work")))
                .isInstanceOf(ConflictException.class);
    }
}
