package com.queueflow.service;

import com.queueflow.entity.Organization;
import com.queueflow.entity.QueueService;
import com.queueflow.exception.AppException;
import com.queueflow.repository.QueueServiceRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class QueueServiceService {

    private final QueueServiceRepository queueServiceRepository;
    private final OrganizationService organizationService;

    @Transactional(readOnly = true)
    public List<QueueService> findAll() {
        return queueServiceRepository.findAll();
    }

    @Transactional(readOnly = true)
    public List<QueueService> findByOrganization(Long orgId) {
        Organization org = organizationService.findById(orgId);
        return queueServiceRepository.findByOrganization(org);
    }

    @Transactional(readOnly = true)
    public List<QueueService> findActiveByOrganization(Long orgId) {
        Organization org = organizationService.findById(orgId);
        return queueServiceRepository.findByOrganizationAndActiveTrue(org);
    }

    @Transactional(readOnly = true)
    public QueueService findById(Long id) {
        return queueServiceRepository.findById(id)
                .orElseThrow(() -> new AppException("Service not found"));
    }

    @Transactional
    public QueueService create(Long orgId, String name, String description, int avgServiceTime) {
        Organization org = organizationService.findById(orgId);
        QueueService s = QueueService.builder()
                .name(name.trim())
                .description(description)
                .averageServiceTime(avgServiceTime)
                .active(true)
                .organization(org)
                .build();
        return queueServiceRepository.save(s);
    }

    @Transactional
    public QueueService update(Long id, String name, String description, int avgServiceTime, boolean active) {
        QueueService s = findById(id);
        s.setName(name.trim());
        s.setDescription(description);
        s.setAverageServiceTime(avgServiceTime);
        s.setActive(active);
        return queueServiceRepository.save(s);
    }

    @Transactional
    public QueueService toggleActive(Long id) {
        QueueService s = findById(id);
        s.setActive(!s.isActive());
        return queueServiceRepository.save(s);
    }
}
