package lt.vu.serviceflow.resources;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import lt.vu.serviceflow.catalog.Skill;
import lt.vu.serviceflow.catalog.SkillRepository;
import lt.vu.serviceflow.common.NotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TechnicianAvailabilityService {

    private final TechnicianRepository technicians;
    private final TechnicianSkillRepository technicianSkills;
    private final SkillRepository skills;
    private final WorkingHoursRepository workingHours;
    private final AbsenceRepository absences;

    public TechnicianAvailabilityService(TechnicianRepository technicians, TechnicianSkillRepository technicianSkills,
                                         SkillRepository skills, WorkingHoursRepository workingHours,
                                         AbsenceRepository absences) {
        this.technicians = technicians;
        this.technicianSkills = technicianSkills;
        this.skills = skills;
        this.workingHours = workingHours;
        this.absences = absences;
    }

    @Transactional(readOnly = true)
    public TechnicianAvailability load(Long technicianId) {
        Technician technician = technicians.findById(technicianId)
                .orElseThrow(() -> new NotFoundException("Technician " + technicianId + " not found"));

        Set<Long> skillIds = technicianSkills.findByIdTechnicianId(technicianId).stream()
                .map(link -> link.getId().getSkillId())
                .collect(Collectors.toSet());
        Set<String> skillCodes = skills.findAllById(skillIds).stream()
                .map(Skill::getCode)
                .collect(Collectors.toSet());
        List<TechnicianAvailability.Day> days = workingHours.findByTechnicianIdOrderByWeekday(technicianId).stream()
                .map(w -> new TechnicianAvailability.Day(w.getWeekday(), w.getStartTime(), w.getEndTime()))
                .toList();
        List<TechnicianAvailability.Period> periods = absences.findByTechnicianIdOrderByStartsAt(technicianId).stream()
                .map(a -> new TechnicianAvailability.Period(a.getStartsAt(), a.getEndsAt()))
                .toList();

        return new TechnicianAvailability(technicianId, technician.isActive(), technician.getHomeLatitude(),
                technician.getHomeLongitude(), skillCodes, days, periods);
    }
}
