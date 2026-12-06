package com.queueflow.config;

import com.queueflow.entity.*;
import com.queueflow.enums.*;
import com.queueflow.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * Development seed data. Only runs with the 'dev' profile
 * (active by default in application.properties).
 * NEVER enable this profile in production.
 */
@Slf4j
@Configuration
@Profile("dev")
@RequiredArgsConstructor
public class DataSeeder {

    private final UserRepository userRepository;
    private final OrganizationRepository organizationRepository;
    private final QueueServiceRepository queueServiceRepository;
    private final CounterRepository counterRepository;
    private final PasswordEncoder passwordEncoder;

    @Bean
    CommandLineRunner seedData() {
        return args -> {
            if (userRepository.count() > 0) {
                log.info("Seed data already present, skipping.");
                return;
            }

            User admin = user("admin", "Admin User", "admin123", "9999999999", Role.ADMIN);
            User staff = user("staff", "Front Desk Staff", "staff123", "8888888888", Role.STAFF);
            User user1 = user("user", "Demo User", "user123", "7777777777", Role.USER);
            user("alice", "Alice Kumar", "alice123", "6666666666", Role.USER);
            user("bob", "Bob Singh", "bob123", "5555555555", Role.USER);
            user("carol", "Carol Das", "carol123", "4444444444", Role.USER);

            Organization hospital = Organization.builder()
                    .name("Kuppam General Hospital")
                    .location("Kuppam, Andhra Pradesh")
                    .description("Multi-specialty hospital outpatient department")
                    .active(true)
                    .build();
            hospital = organizationRepository.save(hospital);

            QueueService consultation = service("General Consultation",
                    "Doctor consultation for general medicine", 10, hospital);
            QueueService billing = service("Billing",
                    "Bill payment and insurance counter", 5, hospital);
            QueueService pharmacy = service("Pharmacy",
                    "Medicine dispensing counter", 7, hospital);
            service("Laboratory", "Lab sample collection and reports", 8, hospital);

            counter("OPD Counter 1", "C1", hospital, staff);
            counter("OPD Counter 2", "C2", hospital, staff);
            counter("Billing Counter", "C3", hospital, null);
            counter("Pharmacy Counter", "C4", hospital, null);

            log.info("Seed data created: admin/staff/user + Kuppam General Hospital.");
        };
    }

    private User user(String username, String fullName, String rawPassword,
                      String phone, Role role) {
        return userRepository.save(User.builder()
                .username(username)
                .fullName(fullName)
                .password(passwordEncoder.encode(rawPassword))
                .phone(phone)
                .role(role)
                .active(true)
                .build());
    }

    private QueueService service(String name, String desc, int avgMin, Organization org) {
        return queueServiceRepository.save(QueueService.builder()
                .name(name).description(desc).averageServiceTime(avgMin)
                .active(true).organization(org).build());
    }

    private void counter(String name, String number, Organization org, User staff) {
        counterRepository.save(Counter.builder()
                .name(name).counterNumber(number).organization(org)
                .assignedStaff(staff).status(CounterStatus.AVAILABLE).active(true).build());
    }
}
