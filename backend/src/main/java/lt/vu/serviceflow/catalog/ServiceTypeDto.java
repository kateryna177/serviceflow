package lt.vu.serviceflow.catalog;

import java.util.Comparator;
import java.util.List;

public record ServiceTypeDto(
        Long id,
        String code,
        String name,
        String description,
        int defaultDurationMin,
        int basePriority,
        int slaHours,
        boolean active,
        List<SkillDto> skills) {

    public static ServiceTypeDto from(ServiceType st) {
        List<SkillDto> skills = st.getSkills().stream()
                .sorted(Comparator.comparing(Skill::getCode))
                .map(SkillDto::from)
                .toList();
        return new ServiceTypeDto(st.getId(), st.getCode(), st.getName(), st.getDescription(),
                st.getDefaultDurationMin(), st.getBasePriority(), st.getSlaHours(), st.isActive(), skills);
    }
}
