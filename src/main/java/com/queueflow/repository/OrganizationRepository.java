package com.queueflow.repository;

import com.queueflow.entity.Organization;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface OrganizationRepository extends JpaRepository<Organization, Long> {
    List<Organization> findByActiveTrueOrderByNameAsc();
}
