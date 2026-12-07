package com.whtngml.subscription_cancel_guide.controller;

import com.whtngml.subscription_cancel_guide.domain.AppUser;
import com.whtngml.subscription_cancel_guide.domain.BillingPeriod;
import com.whtngml.subscription_cancel_guide.domain.PaymentRoute;
import com.whtngml.subscription_cancel_guide.dto.UserSubscriptionForm;
import com.whtngml.subscription_cancel_guide.service.UserAccountService;
import com.whtngml.subscription_cancel_guide.service.UserAlertPreferenceService;
import com.whtngml.subscription_cancel_guide.service.UserSubscriptionService;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.user.DefaultOAuth2User;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PostMapping;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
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
    private final UserAlertPreferenceService alertPreferences;
    private final UserSubscriptionService subscriptions;
    private final SecurityContextRepository securityContextRepository;

    @PostMapping("/local-test/login")
    public String login(HttpServletRequest request, HttpServletResponse response) {
        var principal = new DefaultOAuth2User(
                List.of(new SimpleGrantedAuthority("ROLE_USER")),
                Map.of("id", SUBJECT, "name", "로컬 테스트 계정", "email", "local-test@example.invalid"), "id");
        var authentication = new OAuth2AuthenticationToken(principal, principal.getAuthorities(), PROVIDER);
        UserAccountService.RegistrationResult registration = accounts.register(authentication);
        if (registration.created()) seed(registration.account());

        request.changeSessionId();
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        securityContextRepository.saveContext(context, request, response);
        return "redirect:/my/subscriptions";
    }

    private void seed(AppUser owner) {
        alertPreferences.saveEmail(owner, null, false, 3);
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Seoul"));
        createSample(owner, "샘플 영상 서비스", "샘플 월간 요금제", "13500", BillingPeriod.MONTHLY,
                today.plusDays(6), 8);
        createSample(owner, "샘플 음악 서비스", "샘플 연간 요금제", "39000", BillingPeriod.YEARLY,
                today.plusDays(19), 24);
    }

    private void createSample(AppUser owner, String serviceName, String planName, String amount,
                              BillingPeriod period, LocalDate nextBillingDate, int monthlyUsage) {
        UserSubscriptionForm form = new UserSubscriptionForm();
        form.setServiceName(serviceName);
        form.setPlanName(planName);
        form.setBillingAmountKrw(new BigDecimal(amount));
        form.setBillingPeriod(period);
        form.setNextBillingDate(nextBillingDate);
        form.setPaymentRoute(PaymentRoute.WEBSITE);
        form.setMonthlyUsageCount(monthlyUsage);
        form.setInAppAlertEnabled(true);
        form.setEmailAlertEnabled(false);
        subscriptions.create(owner, form);
    }
}
