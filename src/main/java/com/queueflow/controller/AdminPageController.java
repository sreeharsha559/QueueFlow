package com.queueflow.controller;

import com.queueflow.entity.Organization;
import com.queueflow.entity.User;
import com.queueflow.enums.Role;
import com.queueflow.exception.AppException;
import com.queueflow.repository.UserRepository;
import com.queueflow.security.CustomUserDetailsService;
import com.queueflow.service.*;
import com.queueflow.util.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;

@Controller
@RequestMapping("/admin")
@RequiredArgsConstructor
public class AdminPageController {

    private final CurrentUser currentUser;
    private final AnalyticsService analyticsService;
    private final UserRepository userRepository;
    private final UserService userService;
    private final OrganizationService organizationService;
    private final QueueServiceService queueServiceService;
    private final CounterService counterService;
    private final PasswordEncoder passwordEncoder;

    @GetMapping("/dashboard")
    public String dashboard(Model model) {
        model.addAttribute("user", currentUser.get());
        model.addAttribute("stats", analyticsService.dashboardStats());
        return "admin/dashboard";
    }

    // ---------------- Users ----------------

    @GetMapping("/users")
    public String users(@RequestParam(required = false) String q, Model model) {
        model.addAttribute("user", currentUser.get());
        List<User> users = (q == null || q.isBlank())
                ? userRepository.findAll()
                : userRepository.findByUsernameContainingIgnoreCaseOrFullNameContainingIgnoreCase(q, q);
        model.addAttribute("users", users);
        model.addAttribute("q", q);
        return "admin/users";
    }

    @PostMapping("/users/{id}/toggle-active")
    public String toggleUser(@PathVariable Long id, RedirectAttributes ra) {
        User u = userRepository.findById(id).orElseThrow(() -> new AppException("User not found"));
        u.setActive(!u.isActive());
        userRepository.save(u);
        ra.addFlashAttribute("success", "User " + u.getUsername() + " is now " + (u.isActive() ? "active" : "inactive") + ".");
        return "redirect:/admin/users";
    }

    @PostMapping("/users/{id}/role")
    public String changeRole(@PathVariable Long id, @RequestParam String role, RedirectAttributes ra) {
        User u = userRepository.findById(id).orElseThrow(() -> new AppException("User not found"));
        u.setRole(Role.valueOf(role));
        userRepository.save(u);
        ra.addFlashAttribute("success", "Role updated for " + u.getUsername() + ".");
        return "redirect:/admin/users";
    }

    @PostMapping("/users/create")
    public String createUser(@RequestParam String fullName,
                             @RequestParam String username,
                             @RequestParam String password,
                             @RequestParam String phone,
                             @RequestParam String role,
                             RedirectAttributes ra) {
        if (userRepository.existsByUsername(username)) {
            ra.addFlashAttribute("error", "Username already exists.");
            return "redirect:/admin/users";
        }
        Role r;
        try { r = Role.valueOf(role); }
        catch (IllegalArgumentException e) { r = Role.USER; }
        userRepository.save(User.builder()
                .fullName(fullName).username(username)
                .password(passwordEncoder.encode(password))
                .phone(phone).role(r).active(true).build());
        ra.addFlashAttribute("success", "User created.");
        return "redirect:/admin/users";
    }

    // ---------------- Organizations ----------------

    @GetMapping("/organizations")
    public String organizations(Model model) {
        model.addAttribute("user", currentUser.get());
        model.addAttribute("organizations", organizationService.findAll());
        return "admin/organizations";
    }

    @PostMapping("/organizations/save")
    public String saveOrganization(@RequestParam(required = false) Long id,
                                   @RequestParam String name,
                                   @RequestParam(required = false) String location,
                                   @RequestParam(required = false) String description,
                                   RedirectAttributes ra) {
        Organization org;
        if (id == null) {
            org = Organization.builder().active(true).build();
        } else {
            org = organizationService.findById(id);
        }
        org.setName(name);
        org.setLocation(location);
        org.setDescription(description);
        organizationService.save(org);
        ra.addFlashAttribute("success", "Organization saved.");
        return "redirect:/admin/organizations";
    }

    @PostMapping("/organizations/{id}/toggle")
    public String toggleOrg(@PathVariable Long id, RedirectAttributes ra) {
        organizationService.toggleActive(id);
        ra.addFlashAttribute("success", "Organization status updated.");
        return "redirect:/admin/organizations";
    }

    // ---------------- Services ----------------

    @GetMapping("/services")
    public String services(Model model) {
        model.addAttribute("user", currentUser.get());
        model.addAttribute("services", queueServiceService.findAll());
        model.addAttribute("organizations", organizationService.findAll());
        return "admin/services";
    }

    @PostMapping("/services/save")
    public String saveService(@RequestParam(required = false) Long id,
                              @RequestParam Long orgId,
                              @RequestParam String name,
                              @RequestParam(required = false) String description,
                              @RequestParam int avgServiceTime,
                              @RequestParam(required = false) String[] active,
                              RedirectAttributes ra) {
        boolean isActive = active != null && java.util.Arrays.asList(active).contains("true");
        if (id == null) {
            queueServiceService.create(orgId, name, description, avgServiceTime);
        } else {
            queueServiceService.update(id, name, description, avgServiceTime, isActive);
        }
        ra.addFlashAttribute("success", "Service saved.");
        return "redirect:/admin/services";
    }

    @PostMapping("/services/{id}/toggle")
    public String toggleService(@PathVariable Long id, RedirectAttributes ra) {
        queueServiceService.toggleActive(id);
        ra.addFlashAttribute("success", "Service status updated.");
        return "redirect:/admin/services";
    }

    // ---------------- Counters ----------------

    @GetMapping("/counters")
    public String counters(Model model) {
        model.addAttribute("user", currentUser.get());
        model.addAttribute("counters", counterService.findAll());
        model.addAttribute("organizations", organizationService.findAll());
        model.addAttribute("staff", userRepository.findByRole(Role.STAFF));
        return "admin/counters";
    }

    @PostMapping("/counters/save")
    public String saveCounter(@RequestParam(required = false) Long id,
                              @RequestParam Long orgId,
                              @RequestParam String name,
                              @RequestParam String counterNumber,
                              @RequestParam(required = false) Long staffId,
                              @RequestParam(required = false) String[] active,
                              RedirectAttributes ra) {
        boolean isActive = active == null || java.util.Arrays.asList(active).contains("true");
        try {
            if (id == null) {
                counterService.create(orgId, name, counterNumber, staffId);
            } else {
                counterService.update(id, name, counterNumber, orgId, staffId, isActive);
            }
            ra.addFlashAttribute("success", "Counter saved.");
        } catch (AppException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/counters";
    }

    @PostMapping("/counters/{id}/toggle")
    public String toggleCounter(@PathVariable Long id, RedirectAttributes ra) {
        var c = counterService.findById(id);
        // toggling active flag via update path
        counterService.update(id, c.getName(), c.getCounterNumber(),
                c.getOrganization().getId(),
                c.getAssignedStaff() == null ? null : c.getAssignedStaff().getId(),
                !c.isActive());
        ra.addFlashAttribute("success", "Counter status updated.");
        return "redirect:/admin/counters";
    }
}
