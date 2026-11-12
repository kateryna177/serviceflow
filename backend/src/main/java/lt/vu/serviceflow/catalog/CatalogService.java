package lt.vu.serviceflow.catalog;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import lt.vu.serviceflow.common.BadRequestException;
import lt.vu.serviceflow.common.ConflictException;
import lt.vu.serviceflow.common.NotFoundException;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CatalogService {

    private final SkillRepository skills;
    private final ServiceTypeRepository serviceTypes;

    public CatalogService(SkillRepository skills, ServiceTypeRepository serviceTypes) {
        this.skills = skills;
        this.serviceTypes = serviceTypes;
    }

    @Transactional(readOnly = true)
    public List<SkillDto> listSkills() {
        return skills.findAll(Sort.by("name")).stream().map(SkillDto::from).toList();
    }

    @Transactional
    public SkillDto createSkill(SkillRequest req) {
        String code = req.code().trim();
        if (skills.existsByCodeIgnoreCase(code)) {
            throw new ConflictException("Skill code already exists: " + code);
        }
        return SkillDto.from(skills.save(new Skill(code, req.name().trim())));
    }

    /** Active services only: this is what customers see when they order. */
    @Transactional(readOnly = true)
    public List<ServiceTypeDto> listActiveServiceTypes() {
        return serviceTypes.findByActiveTrueOrderByName().stream().map(ServiceTypeDto::from).toList();
    }

    @Transactional(readOnly = true)
    public List<ServiceTypeDto> listAllServiceTypes() {
        return serviceTypes.findAllByOrderByName().stream().map(ServiceTypeDto::from).toList();
    }

    @Transactional
    public ServiceTypeDto createServiceType(ServiceTypeRequest req) {
        String code = req.code().trim();
        if (serviceTypes.existsByCodeIgnoreCase(code)) {
            throw new ConflictException("Service type code already exists: " + code);
        }
        ServiceType serviceType = new ServiceType();
        apply(serviceType, req);
        return ServiceTypeDto.from(serviceTypes.save(serviceType));
    }

    @Transactional
    public ServiceTypeDto updateServiceType(Long id, ServiceTypeRequest req) {
        ServiceType serviceType = serviceTypes.findById(id)
                .orElseThrow(() -> new NotFoundException("Service type " + id + " not found"));
        String code = req.code().trim();
        if (!serviceType.getCode().equalsIgnoreCase(code) && serviceTypes.existsByCodeIgnoreCase(code)) {
            throw new ConflictException("Service type code already exists: " + code);
        }
        apply(serviceType, req);
        return ServiceTypeDto.from(serviceTypes.save(serviceType));
    }

    private void apply(ServiceType serviceType, ServiceTypeRequest req) {
        Set<Long> skillIds = req.skillIds();
        List<Skill> found = skills.findAllById(skillIds);
        if (found.size() != skillIds.size()) {
            throw new BadRequestException("One or more skills do not exist");
        }
        String description = req.description() == null || req.description().isBlank() ? null : req.description().trim();
        serviceType.update(req.code().trim(), req.name().trim(), description, req.defaultDurationMin(),
                req.basePriority(), req.slaHours(), req.active() == null || req.active(), new HashSet<>(found));
    }
}
