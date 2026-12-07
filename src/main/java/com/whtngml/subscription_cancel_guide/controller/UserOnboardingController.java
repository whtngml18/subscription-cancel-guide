package com.whtngml.subscription_cancel_guide.controller;

import com.whtngml.subscription_cancel_guide.domain.AppUser;
import com.whtngml.subscription_cancel_guide.dto.OnboardingAlertForm;
import com.whtngml.subscription_cancel_guide.service.UserAccountService;
import com.whtngml.subscription_cancel_guide.service.UserAlertPreferenceService;
import jakarta.validation.Valid;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import jakarta.servlet.http.HttpSession;

@Controller
public class UserOnboardingController {
    private final UserAccountService accounts;
    private final UserAlertPreferenceService preferences;

    public UserOnboardingController(UserAccountService accounts, UserAlertPreferenceService preferences) {
        this.accounts = accounts;
        this.preferences = preferences;
    }

    @GetMapping("/my/onboarding")
    public String onboarding(Authentication authentication, Model model) {
        AppUser owner = account(authentication);
        if (preferences.hasPreference(owner)) return "redirect:/my/subscriptions";
        model.addAttribute("account", owner);
        model.addAttribute("onboardingForm", OnboardingAlertForm.forAccount(owner));
        return "account-onboarding";
    }

    @PostMapping("/my/onboarding/alerts")
    public String save(Authentication authentication,
                       @Valid @ModelAttribute("onboardingForm") OnboardingAlertForm form,
                       BindingResult result, Model model, HttpSession session) {
        AppUser owner = account(authentication);
        if (preferences.hasPreference(owner)) return "redirect:/my/subscriptions";
        if (form.isEmailEnabled() && !form.isEmailConsent()) {
            result.rejectValue("emailConsent", "consent.required", "이메일 알림 수신에 동의해 주세요.");
        }
        if (form.isEmailEnabled() && (form.getEmailAddress() == null || form.getEmailAddress().isBlank())) {
            result.rejectValue("emailAddress", "email.required", "알림을 받을 이메일 주소를 입력해 주세요.");
        }
        if (result.hasErrors()) {
            model.addAttribute("account", owner);
            return "account-onboarding";
        }
        preferences.saveEmail(owner, form.getEmailAddress(), form.isEmailEnabled(), form.getReminderDays());
        Object savedTarget = session.getAttribute("postLoginTarget");
        session.removeAttribute("postLoginTarget");
        if (savedTarget instanceof String target && target.startsWith("/my/") && !target.startsWith("//")) {
            return "redirect:" + target;
        }
        return "redirect:/my/subscriptions?onboarded";
    }

    private AppUser account(Authentication authentication) {
        if (!(authentication instanceof OAuth2AuthenticationToken token)) {
            throw new AccessDeniedException("Google 또는 카카오 로그인 계정이 필요합니다.");
        }
        return accounts.requireAccount(token);
    }
}
