package com.whtngml.subscription_cancel_guide.controller;

import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;

@Controller
public class AuthController {
    private final ClientRegistrationRepository registrations;
    private final boolean localTestLoginEnabled;

    public AuthController(ClientRegistrationRepository registrations,
                          @Value("${app.local-test-login.enabled:false}") boolean localTestLoginEnabled) {
        this.registrations = registrations;
        this.localTestLoginEnabled = localTestLoginEnabled;
    }

    @GetMapping("/login")
    public String login(Model model) {
        model.addAttribute("googleEnabled", registrations.findByRegistrationId("google") != null);
        model.addAttribute("kakaoEnabled", registrations.findByRegistrationId("kakao") != null);
        model.addAttribute("localTestLoginEnabled", localTestLoginEnabled);
        return "login";
    }

    @PostMapping("/logout")
    public String logout(HttpServletRequest request, HttpServletResponse response, Authentication authentication) {
        new SecurityContextLogoutHandler().logout(request, response, authentication);
        return "redirect:/services";
    }
}
