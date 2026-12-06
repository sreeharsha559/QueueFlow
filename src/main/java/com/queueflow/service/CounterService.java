package com.queueflow.service;

import com.queueflow.entity.Counter;
import com.queueflow.entity.Organization;
import com.queueflow.entity.User;
import com.queueflow.enums.CounterStatus;
import com.queueflow.enums.Role;
import com.queueflow.exception.AppException;
import com.queueflow.repository.CounterRepository;
import com.queueflow.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class CounterService {

    private final CounterRepository counterRepository;
    private final OrganizationService organizationService;
    private final UserRepository userRepository;

    @Transactional(readOnly = true)
    public List<Counter> findAll() {
        return counterRepository.findAll();
    }

    @Transactional(readOnly = true)
    public List<Counter> findByOrganization(Long orgId) {
        return counterRepository.findByOrganization(organizationService.findById(orgId));
    }

    @Transactional(readOnly = true)
    public Counter findById(Long id) {
        return counterRepository.findById(id)
                .orElseThrow(() -> new AppException("Counter not found"));
    }

    @Transactional
    public Counter create(Long orgId, String name, String counterNumber, Long staffId) {
        Organization org = organizationService.findById(orgId);
        User staff = null;
        if (staffId != null) {
            staff = userRepository.findById(staffId)
                    .orElseThrow(() -> new AppException("Staff not found"));
            if (staff.getRole() != Role.STAFF && staff.getRole() != Role.ADMIN) {
                throw new AppException("Assigned user must have STAFF or ADMIN role.");
            }
        }
        Counter c = Counter.builder()
                .name(name.trim())
                .counterNumber(counterNumber.trim())
                .organization(org)
                .assignedStaff(staff)
                .status(CounterStatus.AVAILABLE)
                .active(true)
                .build();
        return counterRepository.save(c);
    }

    @Transactional
    public Counter update(Long id, String name, String counterNumber, Long orgId, Long staffId, boolean active) {
        Counter c = findById(id);
        c.setName(name.trim());
        c.setCounterNumber(counterNumber.trim());
        c.setOrganization(organizationService.findById(orgId));
        c.setActive(active);
        if (staffId != null) {
            User staff = userRepository.findById(staffId)
                    .orElseThrow(() -> new AppException("Staff not found"));
            if (staff.getRole() != Role.STAFF && staff.getRole() != Role.ADMIN) {
                throw new AppException("Assigned user must have STAFF or ADMIN role.");
            }
            c.setAssignedStaff(staff);
        } else {
            c.setAssignedStaff(null);
        }
        return counterRepository.save(c);
    }

    @Transactional
    public Counter assignStaff(Long counterId, Long staffId) {
        Counter c = findById(counterId);
        if (staffId == null) {
            c.setAssignedStaff(null);
        } else {
            User staff = userRepository.findById(staffId)
                    .orElseThrow(() -> new AppException("Staff not found"));
            if (staff.getRole() != Role.STAFF && staff.getRole() != Role.ADMIN) {
                throw new AppException("Assigned user must have STAFF or ADMIN role.");
            }
            c.setAssignedStaff(staff);
        }
        return counterRepository.save(c);
    }
}
