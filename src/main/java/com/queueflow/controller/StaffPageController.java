package com.queueflow.controller;

import com.queueflow.service.TokenService;
import com.queueflow.util.CurrentUser;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
@RequiredArgsConstructor
public class StaffPageController {

    private final CurrentUser currentUser;
    private final TokenService tokenService;

    @GetMapping("/staff/dashboard")
    public String dashboard(Model model) {
        var user = currentUser.get();
        model.addAttribute("user", user);
        model.addAttribute("staffData", tokenService.staffDashboardData(user));
        return "staff/dashboard";
    }
}
