package com.whtngml.subscription_cancel_guide.controller;

import com.whtngml.subscription_cancel_guide.domain.AppUser;
import com.whtngml.subscription_cancel_guide.dto.UserAlertPreferenceForm;
import com.whtngml.subscription_cancel_guide.repository.NotificationDeliveryRepository;
import com.whtngml.subscription_cancel_guide.repository.UserAlertPreferenceRepository;
import com.whtngml.subscription_cancel_guide.service.UserAccountService;
import com.whtngml.subscription_cancel_guide.service.UserAlertPreferenceService;
import com.whtngml.subscription_cancel_guide.service.EmailNotificationSender;
import com.whtngml.subscription_cancel_guide.ai.PlanAdviceClient;
import org.springframework.beans.factory.ObjectProvider;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;

@Controller
public class UserAlertSettingsController {
    private final UserAccountService accounts;
    private final UserAlertPreferenceService preferences;
    private final NotificationDeliveryRepository deliveries;
    private final UserAlertPreferenceRepository preferenceRepository;
    private final ObjectProvider<EmailNotificationSender> emailSenders;
    private final PlanAdviceClient planAdviceClient;

    public UserAlertSettingsController(UserAccountService accounts, UserAlertPreferenceService preferences,
                                       NotificationDeliveryRepository deliveries,
                                       UserAlertPreferenceRepository preferenceRepository,
                                       ObjectProvider<EmailNotificationSender> emailSenders,
                                       PlanAdviceClient planAdviceClient) {
        this.accounts = accounts;
        this.preferences = preferences;
        this.deliveries = deliveries;
        this.preferenceRepository = preferenceRepository;
        this.emailSenders = emailSenders;
        this.planAdviceClient = planAdviceClient;
    }

    @GetMapping("/my/settings")
    public String settings(Authentication authentication, Model model) {
        AppUser owner = account(authentication);
        fill(model, owner, preferences.formFor(owner));
        return "alert-settings";
    }

    @PostMapping("/my/settings/alerts")
    public String save(Authentication authentication, @Valid UserAlertPreferenceForm form,
                       BindingResult result, Model model) {
        AppUser owner = account(authentication);
        if (form.isEmailEnabled() && !form.isEmailConsent()) {
            result.rejectValue("emailConsent", "consent.required", "이메일 알림에 동의해 주세요.");
        }
        if (form.isEmailEnabled() && (form.getEmailAddress() == null || form.getEmailAddress().isBlank())) {
            result.rejectValue("emailAddress", "email.required", "알림을 받을 이메일 주소를 입력해 주세요.");
        }
        if (form.isAiPlanAdviceEnabled() && !form.isAiPlanAdviceConsent()) {
            result.rejectValue("aiPlanAdviceConsent", "consent.required", "AI 요금제 분석에 정보 전달을 동의해 주세요.");
        }
        if (result.hasErrors()) {
            fill(model, owner, form);
            model.addAttribute("saveError", "알림 설정을 저장하지 못했어요. 입력값을 확인해 주세요.");
            return "alert-settings";
        }
        preferences.save(owner, form);
        return "redirect:/my/settings?saved";
    }

    @PostMapping("/my/settings/test-email")
    public String sendTestEmail(Authentication authentication) {
        AppUser owner = account(authentication);
        var preference = preferenceRepository.findByOwner_Id(owner.getId()).orElse(null);
        if (preference == null || !preference.isEmailEnabled() || preference.getEmailConsentAt() == null
                || preference.getEmailAddress() == null || preference.getEmailAddress().isBlank()) {
            return "redirect:/my/settings?testEmail=not-enabled";
        }

        EmailNotificationSender sender = emailSenders.getIfAvailable();
        if (sender == null || !sender.isReady()) {
            return "redirect:/my/settings?testEmail=not-ready";
        }

        try {
            sender.sendTest(preference.getEmailAddress());
            return "redirect:/my/settings?testEmail=sent";
        } catch (RuntimeException exception) {
            return "redirect:/my/settings?testEmail=failed";
        }
    }

    private AppUser account(Authentication authentication) {
        if (!(authentication instanceof OAuth2AuthenticationToken token)) {
            throw new AccessDeniedException("알림 설정은 Google 또는 카카오 로그인으로 이용할 수 있습니다.");
        }
        return accounts.requireAccount(token);
    }

    private void fill(Model model, AppUser owner, UserAlertPreferenceForm form) {
        model.addAttribute("account", owner);
        model.addAttribute("alertForm", form);
        model.addAttribute("deliveries", deliveries.findTop20ByUserSubscription_Owner_IdOrderByCreatedAtDesc(owner.getId()));
        model.addAttribute("aiAdviceAvailable", planAdviceClient.isAvailable());
        EmailNotificationSender emailSender = emailSenders.getIfAvailable();
        model.addAttribute("emailDeliveryReady", emailSender != null && emailSender.isReady());
    }
}
