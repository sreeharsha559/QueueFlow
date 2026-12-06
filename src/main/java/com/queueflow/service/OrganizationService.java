package com.queueflow.service;

import com.queueflow.entity.Organization;
import com.queueflow.exception.AppException;
import com.queueflow.repository.OrganizationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class OrganizationService {

    private final OrganizationRepository organizationRepository;

    @Transactional(readOnly = true)
    public List<Organization> findAll() {
        return organizationRepository.findAll();
    }

    @Transactional(readOnly = true)
    public List<Organization> findActive() {
        return organizationRepository.findByActiveTrueOrderByNameAsc();
    }

    @Transactional(readOnly = true)
    public Organization findById(Long id) {
        return organizationRepository.findById(id)
                .orElseThrow(() -> new AppException("Organization not found"));
    }

    @Transactional
    public Organization save(Organization org) {
        return organizationRepository.save(org);
    }

    @Transactional
    public Organization toggleActive(Long id) {
        Organization org = findById(id);
        org.setActive(!org.isActive());
        return organizationRepository.save(org);
    }
}
