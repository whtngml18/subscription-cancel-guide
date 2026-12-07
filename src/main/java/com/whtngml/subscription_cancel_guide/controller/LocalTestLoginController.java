package com.whtngml.subscription_cancel_guide.controller;

import com.whtngml.subscription_cancel_guide.config.LocalDemoData;
import com.whtngml.subscription_cancel_guide.service.UserAccountService;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.user.DefaultOAuth2User;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.savedrequest.HttpSessionRequestCache;
import org.springframework.security.web.savedrequest.SavedRequest;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PostMapping;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import java.util.Map;

/** Local-only sign-in fixture. This controller does not exist without the local-test profile. */
@Controller
@Profile("local-test")
@RequiredArgsConstructor
public class LocalTestLoginController {
    private static final String PROVIDER = "local-test";
    private static final String SUBJECT = "preview-user";

    private final UserAccountService accounts;
    private final LocalDemoData demoData;
    private final SecurityContextRepository securityContextRepository;

    @PostMapping("/local-test/login")
    public String login(HttpServletRequest request, HttpServletResponse response) {
        var principal = new DefaultOAuth2User(
                List.of(new SimpleGrantedAuthority("ROLE_USER")),
                Map.of("id", SUBJECT, "name", "로컬 테스트 계정", "email", "local-test@example.invalid"), "id");
        var authentication = new OAuth2AuthenticationToken(principal, principal.getAuthorities(), PROVIDER);
        UserAccountService.RegistrationResult registration = accounts.register(authentication);
        if (registration.created()) demoData.seedAccount(registration.account());

        request.changeSessionId();
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        securityContextRepository.saveContext(context, request, response);
        return "redirect:" + savedMyTarget(request, response);
    }

    // 로그인 전에 가려던 /my/ 주소(예: 계산기의 저장 화면)가 있으면 그곳으로 돌아간다
    private String savedMyTarget(HttpServletRequest request, HttpServletResponse response) {
        SavedRequest saved = new HttpSessionRequestCache().getRequest(request, response);
        if (saved == null) return "/my/subscriptions";
        java.net.URI uri = java.net.URI.create(saved.getRedirectUrl());
        String path = uri.getRawPath();
        if (path == null || !path.startsWith("/my/") || path.contains("..")) return "/my/subscriptions";
        return path + (uri.getRawQuery() == null ? "" : "?" + uri.getRawQuery());
    }
}
