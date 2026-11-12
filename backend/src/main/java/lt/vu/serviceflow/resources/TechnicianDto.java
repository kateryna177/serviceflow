package lt.vu.serviceflow.resources;

import java.util.List;

public record TechnicianDto(
        Long userId,
        String fullName,
        String email,
        double homeLatitude,
        double homeLongitude,
        boolean active,
        List<TechnicianSkillDto> skills,
        List<WorkingHoursDto> workingHours,
        List<AbsenceDto> absences) {
}
