package lt.vu.serviceflow.catalog;

public record SkillDto(Long id, String code, String name) {

    public static SkillDto from(Skill s) {
        return new SkillDto(s.getId(), s.getCode(), s.getName());
    }
}
