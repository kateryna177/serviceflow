package lt.vu.serviceflow.resources;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.time.LocalTime;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import lt.vu.serviceflow.catalog.SkillRepository;
import lt.vu.serviceflow.common.BadRequestException;
import lt.vu.serviceflow.common.ConflictException;
import lt.vu.serviceflow.users.AppUser;
import lt.vu.serviceflow.users.Role;
import lt.vu.serviceflow.users.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class TechnicianServiceTest {

    @Mock TechnicianRepository technicians;
    @Mock UserRepository users;
    @Mock SkillRepository skills;
    @Mock TechnicianSkillRepository technicianSkills;
    @Mock WorkingHoursRepository workingHours;
    @Mock AbsenceRepository absences;

    private TechnicianService service() {
        return new TechnicianService(technicians, users, skills, technicianSkills, workingHours, absences);
    }

    private static AppUser user(long id, Role role) {
        AppUser u = new AppUser("t" + id + "@example.com", "hash", "Tech " + id, null, role);
        ReflectionTestUtils.setField(u, "id", id);
        return u;
    }

    private void technicianExists(long id) {
        when(technicians.findById(id)).thenReturn(Optional.of(new Technician(id, 55.9, 23.3)));
    }

    // ---- profile creation

    @Test
    void createRejectsAccountThatIsNotATechnician() {
        when(users.findById(7L)).thenReturn(Optional.of(user(7, Role.CUSTOMER)));

        assertThatThrownBy(() -> service().create(new CreateTechnicianRequest(7L, 55.9, 23.3)))
                .isInstanceOf(BadRequestException.class);
        verify(technicians, never()).save(any());
    }

    @Test
    void createRejectsSecondProfileForTheSameTechnician() {
        when(users.findById(7L)).thenReturn(Optional.of(user(7, Role.TECHNICIAN)));
        when(technicians.existsById(7L)).thenReturn(true);

        assertThatThrownBy(() -> service().create(new CreateTechnicianRequest(7L, 55.9, 23.3)))
                .isInstanceOf(ConflictException.class);
        verify(technicians, never()).save(any());
    }

    @Test
    void createRejectsCoordinatesOutOfRange() {
        assertThatThrownBy(() -> service().create(new CreateTechnicianRequest(7L, 95.0, 23.3)))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service().create(new CreateTechnicianRequest(7L, 55.9, 190.0)))
                .isInstanceOf(BadRequestException.class);
    }

    // ---- skills

    @Test
    void setSkillsRejectsTheSameSkillTwice() {
        technicianExists(7L);
        SetSkillsRequest req = new SetSkillsRequest(List.of(new SkillLevelRequest(1L, 2), new SkillLevelRequest(1L, 3)));

        assertThatThrownBy(() -> service().setSkills(7L, req)).isInstanceOf(BadRequestException.class);
        verify(technicianSkills, never()).deleteByIdTechnicianId(any());
    }

    @Test
    void setSkillsRejectsUnknownSkill() {
        technicianExists(7L);
        when(skills.findAllById(Set.of(1L, 99L))).thenReturn(Collections.emptyList());
        SetSkillsRequest req = new SetSkillsRequest(List.of(new SkillLevelRequest(1L, 2), new SkillLevelRequest(99L, 1)));

        assertThatThrownBy(() -> service().setSkills(7L, req)).isInstanceOf(BadRequestException.class);
        verify(technicianSkills, never()).deleteByIdTechnicianId(any());
    }

    // ---- working hours

    @Test
    void setWorkingHoursRejectsDuplicateWeekday() {
        technicianExists(7L);
        SetWorkingHoursRequest req = new SetWorkingHoursRequest(List.of(
                new WorkingHoursDto(1, LocalTime.of(8, 0), LocalTime.of(16, 0)),
                new WorkingHoursDto(1, LocalTime.of(9, 0), LocalTime.of(17, 0))));

        assertThatThrownBy(() -> service().setWorkingHours(7L, req)).isInstanceOf(BadRequestException.class);
        verify(workingHours, never()).deleteByTechnicianId(any());
    }

    @Test
    void setWorkingHoursRejectsDayThatEndsBeforeItStarts() {
        technicianExists(7L);
        SetWorkingHoursRequest req = new SetWorkingHoursRequest(List.of(
                new WorkingHoursDto(2, LocalTime.of(17, 0), LocalTime.of(8, 0))));

        assertThatThrownBy(() -> service().setWorkingHours(7L, req)).isInstanceOf(BadRequestException.class);
        verify(workingHours, never()).deleteByTechnicianId(any());
    }

    // ---- absences

    @Test
    void addAbsenceRejectsPeriodThatEndsBeforeItStarts() {
        technicianExists(7L);
        Instant start = Instant.parse("2026-12-10T08:00:00Z");
        AbsenceRequest req = new AbsenceRequest(start, start.minusSeconds(3600), "Leave");

        assertThatThrownBy(() -> service().addAbsence(7L, req)).isInstanceOf(BadRequestException.class);
        verify(absences, never()).save(any());
    }
}
