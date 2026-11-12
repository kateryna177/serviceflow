package lt.vu.serviceflow.resources;

import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lt.vu.serviceflow.catalog.Skill;
import lt.vu.serviceflow.catalog.SkillRepository;
import lt.vu.serviceflow.common.BadRequestException;
import lt.vu.serviceflow.common.ConflictException;
import lt.vu.serviceflow.common.NotFoundException;
import lt.vu.serviceflow.users.AppUser;
import lt.vu.serviceflow.users.Role;
import lt.vu.serviceflow.users.UserDto;
import lt.vu.serviceflow.users.UserRepository;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TechnicianService {

    private final TechnicianRepository technicians;
    private final UserRepository users;
    private final SkillRepository skills;
    private final TechnicianSkillRepository technicianSkills;
    private final WorkingHoursRepository workingHours;
    private final AbsenceRepository absences;

    public TechnicianService(TechnicianRepository technicians, UserRepository users, SkillRepository skills,
                             TechnicianSkillRepository technicianSkills, WorkingHoursRepository workingHours,
                             AbsenceRepository absences) {
        this.technicians = technicians;
        this.users = users;
        this.skills = skills;
        this.technicianSkills = technicianSkills;
        this.workingHours = workingHours;
        this.absences = absences;
    }

    @Transactional(readOnly = true)
    public List<TechnicianDto> list() {
        return technicians.findAll(Sort.by("userId")).stream().map(this::toDto).toList();
    }

    @Transactional(readOnly = true)
    public TechnicianDto get(Long id) {
        return toDto(find(id));
    }

    /** Technician accounts that still need a profile. */
    @Transactional(readOnly = true)
    public List<UserDto> candidates() {
        return users.findTechnicianUsersWithoutProfile().stream().map(UserDto::from).toList();
    }

    @Transactional
    public TechnicianDto create(CreateTechnicianRequest req) {
        checkCoordinates(req.homeLatitude(), req.homeLongitude());
        AppUser user = users.findById(req.userId())
                .orElseThrow(() -> new NotFoundException("User " + req.userId() + " not found"));
        if (user.getRole() != Role.TECHNICIAN) {
            throw new BadRequestException("Only accounts with the TECHNICIAN role can have a technician profile");
        }
        if (technicians.existsById(user.getId())) {
            throw new ConflictException("This technician already has a profile");
        }
        Technician technician = technicians.save(new Technician(user.getId(), req.homeLatitude(), req.homeLongitude()));
        return toDto(technician);
    }

    @Transactional
    public TechnicianDto update(Long id, UpdateTechnicianRequest req) {
        checkCoordinates(req.homeLatitude(), req.homeLongitude());
        Technician technician = find(id);
        technician.update(req.homeLatitude(), req.homeLongitude(), req.active());
        return toDto(technicians.save(technician));
    }

    @Transactional
    public TechnicianDto setSkills(Long id, SetSkillsRequest req) {
        Technician technician = find(id);
        Set<Long> skillIds = new HashSet<>();
        for (SkillLevelRequest s : req.skills()) {
            if (!skillIds.add(s.skillId())) {
                throw new BadRequestException("The same skill is listed twice");
            }
        }
        if (skills.findAllById(skillIds).size() != skillIds.size()) {
            throw new BadRequestException("One or more skills do not exist");
        }
        // Replace the whole set. The flush makes the DELETE run before the INSERTs of the same keys.
        technicianSkills.deleteByIdTechnicianId(id);
        technicianSkills.flush();
        technicianSkills.saveAll(req.skills().stream()
                .map(s -> new TechnicianSkill(id, s.skillId(), s.level()))
                .toList());
        return toDto(technician);
    }

    @Transactional
    public TechnicianDto setWorkingHours(Long id, SetWorkingHoursRequest req) {
        Technician technician = find(id);
        Set<Integer> weekdays = new HashSet<>();
        for (WorkingHoursDto day : req.days()) {
            if (!weekdays.add(day.weekday())) {
                throw new BadRequestException("Weekday " + day.weekday() + " is listed twice");
            }
            if (!day.endTime().isAfter(day.startTime())) {
                throw new BadRequestException("Working day must end after it starts (weekday " + day.weekday() + ")");
            }
        }
        workingHours.deleteByTechnicianId(id);
        workingHours.flush();
        workingHours.saveAll(req.days().stream()
                .map(d -> new WorkingHours(id, d.weekday(), d.startTime(), d.endTime()))
                .toList());
        return toDto(technician);
    }

    @Transactional
    public TechnicianDto addAbsence(Long id, AbsenceRequest req) {
        Technician technician = find(id);
        if (!req.endsAt().isAfter(req.startsAt())) {
            throw new BadRequestException("Absence must end after it starts");
        }
        String reason = req.reason() == null || req.reason().isBlank() ? null : req.reason().trim();
        absences.save(new Absence(id, req.startsAt(), req.endsAt(), reason));
        return toDto(technician);
    }

    @Transactional
    public TechnicianDto deleteAbsence(Long id, Long absenceId) {
        Technician technician = find(id);
        Absence absence = absences.findById(absenceId)
                .filter(a -> a.getTechnicianId().equals(id))
                .orElseThrow(() -> new NotFoundException("Absence " + absenceId + " not found"));
        absences.delete(absence);
        return toDto(technician);
    }

    private Technician find(Long id) {
        return technicians.findById(id)
                .orElseThrow(() -> new NotFoundException("Technician " + id + " not found"));
    }

    private static void checkCoordinates(double latitude, double longitude) {
        if (latitude < -90 || latitude > 90 || longitude < -180 || longitude > 180) {
            throw new BadRequestException("Coordinates are out of range");
        }
    }

    private TechnicianDto toDto(Technician t) {
        Long id = t.getUserId();
        AppUser user = users.findById(id)
                .orElseThrow(() -> new NotFoundException("User " + id + " not found"));

        List<TechnicianSkill> links = technicianSkills.findByIdTechnicianId(id);
        Map<Long, Skill> skillsById = skills
                .findAllById(links.stream().map(l -> l.getId().getSkillId()).toList()).stream()
                .collect(Collectors.toMap(Skill::getId, s -> s));
        List<TechnicianSkillDto> skillDtos = links.stream()
                .map(l -> {
                    Skill s = skillsById.get(l.getId().getSkillId());
                    return new TechnicianSkillDto(s.getId(), s.getCode(), s.getName(), l.getLevel());
                })
                .sorted(Comparator.comparing(TechnicianSkillDto::code))
                .toList();

        List<WorkingHoursDto> hours = workingHours.findByTechnicianIdOrderByWeekday(id).stream()
                .map(WorkingHoursDto::from).toList();
        List<AbsenceDto> absenceDtos = absences.findByTechnicianIdOrderByStartsAt(id).stream()
                .map(AbsenceDto::from).toList();

        return new TechnicianDto(id, user.getFullName(), user.getEmail(), t.getHomeLatitude(),
                t.getHomeLongitude(), t.isActive(), skillDtos, hours, absenceDtos);
    }
}
