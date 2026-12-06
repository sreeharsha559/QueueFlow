package com.queueflow.repository;

import com.queueflow.entity.Counter;
import com.queueflow.entity.Organization;
import com.queueflow.entity.User;
import com.queueflow.enums.CounterStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CounterRepository extends JpaRepository<Counter, Long> {
    List<Counter> findByOrganization(Organization organization);
    List<Counter> findByAssignedStaff(User staff);
    List<Counter> findByOrganizationAndStatus(Organization organization, CounterStatus status);
    List<Counter> findByOrganizationAndActiveTrue(Organization organization);
    long countByOrganizationAndStatusAndActiveTrue(Organization organization, CounterStatus status);
}
