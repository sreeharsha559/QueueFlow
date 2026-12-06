package com.queueflow.controller;

import com.queueflow.entity.User;
import com.queueflow.service.OrganizationService;
import com.queueflow.service.QueueServiceService;
import com.queueflow.service.TokenService;
import com.queueflow.util.CurrentUser;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
@RequiredArgsConstructor
public class UserPageController {

    private final CurrentUser currentUser;
    private final TokenService tokenService;
    private final OrganizationService organizationService;
    private final QueueServiceService queueServiceService;

    @GetMapping("/user/dashboard")
    public String dashboard(Model model) {
        User user = currentUser.get();
        model.addAttribute("user", user);
        model.addAttribute("activeTokens", tokenService.myActiveTokens(user));
        model.addAttribute("history", tokenService.myHistory(user).stream().limit(10).toList());
        return "user/dashboard";
    }

    @GetMapping("/user/take-token")
    public String takeTokenPage(Model model) {
        User user = currentUser.get();
        model.addAttribute("user", user);
        model.addAttribute("organizations", organizationService.findActive());
        return "user/take-token";
    }
}
