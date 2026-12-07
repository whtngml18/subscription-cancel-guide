package com.whtngml.subscription_cancel_guide.controller;

import com.whtngml.subscription_cancel_guide.domain.AppUser;
import com.whtngml.subscription_cancel_guide.service.UserAccountService;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import java.time.ZoneId;

@Controller
public class UserProfileController {
    private final UserAccountService accounts;

    public UserProfileController(UserAccountService accounts) {
        this.accounts = accounts;
    }

    @GetMapping("/my/account")
    public String account(Authentication authentication, Model model) {
        if (!(authentication instanceof OAuth2AuthenticationToken token)) {
            throw new AccessDeniedException("계정 정보는 Google 또는 카카오 로그인으로 확인할 수 있습니다.");
        }
        AppUser account = accounts.requireAccount(token);
        model.addAttribute("account", account);
        model.addAttribute("joinedDate", account.getCreatedAt().atZone(ZoneId.of("Asia/Seoul")).toLocalDate());
        model.addAttribute("providerLabel", switch (token.getAuthorizedClientRegistrationId()) {
            case "google" -> "Google";
            case "kakao" -> "카카오";
            case "local-test" -> "로컬 테스트 계정";
            default -> "외부 계정";
        });
        return "my-account";
    }
}
