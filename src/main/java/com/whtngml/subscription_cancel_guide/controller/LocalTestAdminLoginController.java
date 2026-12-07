package com.whtngml.subscription_cancel_guide.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Profile;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PostMapping;

import java.util.List;

/** Local-only admin sign-in for reviewing the admin and contribution flows. */
@Controller
@Profile("local-test")
public class LocalTestAdminLoginController {
    private final SecurityContextRepository securityContextRepository;

    public LocalTestAdminLoginController(SecurityContextRepository securityContextRepository) {
        this.securityContextRepository = securityContextRepository;
    }

    @PostMapping("/local-test/admin-login")
    public String login(HttpServletRequest request, HttpServletResponse response) {
        request.getSession(true);
        request.changeSessionId();

        var authentication = UsernamePasswordAuthenticationToken.authenticated(
                "local-test-admin", null, List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        securityContextRepository.saveContext(context, request, response);
        return "redirect:/admin";
    }
}
