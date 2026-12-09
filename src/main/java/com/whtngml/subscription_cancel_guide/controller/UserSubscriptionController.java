package com.whtngml.subscription_cancel_guide.controller;

import com.whtngml.subscription_cancel_guide.domain.AppUser;
import com.whtngml.subscription_cancel_guide.domain.SubscriptionPlan;
import com.whtngml.subscription_cancel_guide.domain.UserSubscription;
import com.whtngml.subscription_cancel_guide.dto.UserSubscriptionForm;
import com.whtngml.subscription_cancel_guide.repository.SubscriptionPlanRepository;
import com.whtngml.subscription_cancel_guide.service.UserAccountService;
import com.whtngml.subscription_cancel_guide.service.UserSubscriptionService;
import com.whtngml.subscription_cancel_guide.service.PlanRecommendationService;
import com.whtngml.subscription_cancel_guide.service.UserAlertPreferenceService;
import com.whtngml.subscription_cancel_guide.service.CalculatorService;
import com.whtngml.subscription_cancel_guide.dto.CalculatorPlan;
import com.whtngml.subscription_cancel_guide.dto.UsageRecordForm;
import com.whtngml.subscription_cancel_guide.service.UsageTrackingService;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Comparator;
import java.util.stream.Collectors;

@Controller
public class UserSubscriptionController {
    private final UserAccountService accounts;
    private final UserSubscriptionService subscriptions;
    private final SubscriptionPlanRepository plans;
    private final PlanRecommendationService recommendations;
    private final UserAlertPreferenceService alertPreferences;
    private final CalculatorService calculator;
    private final UsageTrackingService usageTracking;
    private final com.whtngml.subscription_cancel_guide.device.DeviceUsageService deviceUsage;

    public UserSubscriptionController(UserAccountService accounts, UserSubscriptionService subscriptions,
                                      SubscriptionPlanRepository plans, PlanRecommendationService recommendations,
                                      UserAlertPreferenceService alertPreferences, CalculatorService calculator,
                                      UsageTrackingService usageTracking,
                                      com.whtngml.subscription_cancel_guide.device.DeviceUsageService deviceUsage) {
        this.deviceUsage = deviceUsage;
        this.accounts = accounts;
        this.subscriptions = subscriptions;
        this.plans = plans;
        this.recommendations = recommendations;
        this.alertPreferences = alertPreferences;
        this.calculator = calculator;
        this.usageTracking = usageTracking;
    }

    @GetMapping("/my/subscriptions/{id}/usage")
    public String usageHistory(Authentication authentication, @PathVariable Long id, Model model) {
        AppUser owner = account(authentication);
        model.addAttribute("account", owner);
        model.addAttribute("subscription", subscriptions.get(owner, id));
        model.addAttribute("usageRecords", usageTracking.history(owner, id));
        model.addAttribute("deviceUsage", com.whtngml.subscription_cancel_guide.device.UsageSummary.of(
                deviceUsage.recent(subscriptions.get(owner, id), 30)));
        model.addAttribute("usageForm", new UsageRecordForm());
        return "subscription-usage";
    }

    @PostMapping("/my/subscriptions/{id}/usage")
    public String saveUsage(Authentication authentication, @PathVariable Long id,
                            @Valid UsageRecordForm form, BindingResult result, Model model) {
        AppUser owner = account(authentication);
        if (result.hasErrors()) {
            model.addAttribute("account", owner);
            model.addAttribute("subscription", subscriptions.get(owner, id));
            model.addAttribute("usageRecords", usageTracking.history(owner, id));
            model.addAttribute("deviceUsage", com.whtngml.subscription_cancel_guide.device.UsageSummary.of(
                    deviceUsage.recent(subscriptions.get(owner, id), 30)));
            model.addAttribute("usageForm", form);
            return "subscription-usage";
        }
        usageTracking.save(owner, id, form);
        return "redirect:/my/subscriptions/" + id + "/usage?saved";
    }

    @GetMapping("/my/subscriptions/import")
    public String importCalculatorSelection(Authentication authentication,
                                           @RequestParam(name = "planIds", required = false) List<Long> planIds,
                                           @RequestParam(name = "usage", required = false) List<Integer> usage,
                                           Model model) {
        account(authentication);
        List<CalculatorPlan> selectedPlans = calculator.plansByIds(planIds);
        List<Integer> selectedUsage = selectedPlans.stream().map(plan -> {
            if (planIds == null || usage == null) return 0;
            int index = planIds.indexOf(plan.id());
            return index >= 0 && index < usage.size() && usage.get(index) != null
                    ? Math.max(0, Math.min(usage.get(index), 10000)) : 0;
        }).toList();
        model.addAttribute("selectedPlans", selectedPlans);
        model.addAttribute("selectedUsage", selectedUsage);
        model.addAttribute("routes", com.whtngml.subscription_cancel_guide.domain.PaymentRoute.values());
        model.addAttribute("periods", com.whtngml.subscription_cancel_guide.domain.BillingPeriod.values());
        return "subscription-import";
    }

    @GetMapping("/my/subscriptions")
    public String list(Authentication authentication, Model model) {
        fillList(model, account(authentication), new UserSubscriptionForm());
        return "my-subscriptions";
    }

    @PostMapping("/my/subscriptions")
    public String create(Authentication authentication, @Valid UserSubscriptionForm form,
                         BindingResult result, Model model,
                         @RequestParam(name = "remainingPlanIds", required = false) List<Long> remainingPlanIds,
                         @RequestParam(name = "remainingUsage", required = false) List<Integer> remainingUsage,
                         @RequestParam(name = "calculatorImport", required = false) Boolean calculatorImport,
                         @RequestParam(name = "confirmCurrent", required = false) Boolean confirmCurrent) {
        AppUser owner = account(authentication);
        if (Boolean.TRUE.equals(calculatorImport) && !Boolean.TRUE.equals(confirmCurrent)) {
            fillList(model, owner, form);
            model.addAttribute("formError", "현재 이용 중인 구독으로 저장하는 데 동의해 주세요.");
            return "my-subscriptions";
        }
        if (result.hasErrors()) {
            fillList(model, owner, form);
            model.addAttribute("formError", "입력한 내용을 확인해 주세요.");
            return "my-subscriptions";
        }
        try {
            subscriptions.create(owner, form);
            if (remainingPlanIds != null && !remainingPlanIds.isEmpty()) {
                StringBuilder next = new StringBuilder("redirect:/my/subscriptions/import?");
                for (int index = 0; index < remainingPlanIds.size(); index++) {
                    if (index > 0) next.append('&');
                    next.append("planIds=").append(remainingPlanIds.get(index));
                    if (remainingUsage != null && index < remainingUsage.size()) {
                        next.append('&').append("usage=").append(remainingUsage.get(index));
                    }
                }
                return next.toString();
            }
            return "redirect:/my/subscriptions?saved";
        } catch (IllegalArgumentException exception) {
            fillList(model, owner, form);
            model.addAttribute("formError", exception.getMessage());
            return "my-subscriptions";
        }
    }

    @GetMapping("/my/subscriptions/{id}/edit")
    public String edit(Authentication authentication, @PathVariable Long id,
                       @RequestParam(name = "plan", required = false) Long planId, Model model) {
        AppUser owner = account(authentication);
        UserSubscription entry = subscriptions.get(owner, id);
        UserSubscriptionForm form = UserSubscriptionForm.from(entry);
        if (planId != null && entry.getService() != null && entry.isActive()) {
            plans.findById(planId).filter(SubscriptionPlan::isActive)
                    .filter(plan -> plan.getSubscription().getId().equals(entry.getService().getId()))
                    .filter(plan -> "KRW".equals(plan.getCurrency()))
                    .ifPresent(plan -> {
                        form.setPlanId(plan.getId());
                        form.setBillingAmountKrw(plan.getAmount());
                        form.setBillingPeriod(plan.getPeriod());
                    });
        }
        model.addAttribute("subscriptionForm", form);
        model.addAttribute("subscriptionId", id);
        model.addAttribute("plans", plans.findAllByActiveTrueOrderBySubscription_NameAscNameAsc());
        model.addAttribute("routes", com.whtngml.subscription_cancel_guide.domain.PaymentRoute.values());
        model.addAttribute("periods", com.whtngml.subscription_cancel_guide.domain.BillingPeriod.values());
        model.addAttribute("serviceName", entry.getServiceName());
        return "my-subscription-form";
    }

    @PostMapping("/my/subscriptions/{id}")
    public String update(Authentication authentication, @PathVariable Long id, @Valid UserSubscriptionForm form,
                         BindingResult result, Model model) {
        AppUser owner = account(authentication);
        if (result.hasErrors()) {
            model.addAttribute("subscriptionForm", form);
            model.addAttribute("subscriptionId", id);
            model.addAttribute("plans", plans.findAllByActiveTrueOrderBySubscription_NameAscNameAsc());
            model.addAttribute("routes", com.whtngml.subscription_cancel_guide.domain.PaymentRoute.values());
            model.addAttribute("periods", com.whtngml.subscription_cancel_guide.domain.BillingPeriod.values());
            model.addAttribute("formError", "입력한 내용을 확인해 주세요.");
            return "my-subscription-form";
        }
        try {
            subscriptions.update(owner, id, form);
            return "redirect:/my/subscriptions?saved";
        } catch (IllegalArgumentException exception) {
            model.addAttribute("subscriptionForm", form);
            model.addAttribute("subscriptionId", id);
            model.addAttribute("plans", plans.findAllByActiveTrueOrderBySubscription_NameAscNameAsc());
            model.addAttribute("routes", com.whtngml.subscription_cancel_guide.domain.PaymentRoute.values());
            model.addAttribute("periods", com.whtngml.subscription_cancel_guide.domain.BillingPeriod.values());
            model.addAttribute("formError", exception.getMessage());
            return "my-subscription-form";
        }
    }

    @PostMapping("/my/subscriptions/{id}/cancel")
    public String cancel(Authentication authentication, @PathVariable Long id) {
        subscriptions.markCanceled(account(authentication), id);
        return "redirect:/my/subscriptions?canceled";
    }

    @PostMapping("/my/subscriptions/{id}/alerts")
    public String updateAlerts(Authentication authentication, @PathVariable Long id,
                               @RequestParam(defaultValue = "false") boolean inAppAlertEnabled,
                               @RequestParam(defaultValue = "false") boolean emailAlertEnabled) {
        subscriptions.updateAlerts(account(authentication), id, inAppAlertEnabled, emailAlertEnabled);
        return "redirect:/my/subscriptions?alertsSaved";
    }

    @PostMapping("/my/subscriptions/{id}/recommendation")
    public String recommend(Authentication authentication, @PathVariable Long id, RedirectAttributes redirect) {
        AppUser owner = account(authentication);
        redirect.addFlashAttribute("recommendationId", id);
        redirect.addFlashAttribute("recommendation", recommendations.advise(owner, id));
        return "redirect:/my/subscriptions";
    }

    @PostMapping("/my/subscriptions/{id}/delete")
    public String delete(Authentication authentication, @PathVariable Long id) {
        subscriptions.delete(account(authentication), id);
        return "redirect:/my/subscriptions?deleted";
    }

    private AppUser account(Authentication authentication) {
        if (!(authentication instanceof OAuth2AuthenticationToken token)) {
            throw new AccessDeniedException("내 구독은 Google 또는 카카오 로그인으로 이용할 수 있습니다.");
        }
        return accounts.requireAccount(token);
    }

    private void fillList(Model model, AppUser owner, UserSubscriptionForm form) {
        List<UserSubscription> rows = subscriptions.list(owner);
        model.addAttribute("account", owner);
        model.addAttribute("aiPlanAdviceEnabled", alertPreferences.aiPlanAdviceEnabled(owner));
        model.addAttribute("subscriptions", rows);
        List<UserSubscription> activeRows = rows.stream().filter(UserSubscription::isActive).toList();
        model.addAttribute("activeSubscriptions", activeRows);
        List<SubscriptionPlan> availablePlans = plans.findAllByActiveTrueOrderBySubscription_NameAscNameAsc();
        model.addAttribute("plans", availablePlans);
        model.addAttribute("plansByService", availablePlans.stream().filter(plan -> "KRW".equals(plan.getCurrency()))
                .collect(Collectors.groupingBy(plan -> plan.getSubscription().getId())));
        model.addAttribute("monthlyTotal", rows.stream().filter(UserSubscription::isActive)
                .map(UserSubscription::getMonthlyCostKrw).reduce(BigDecimal.ZERO, BigDecimal::add));
        UserSubscription upcoming = activeRows.stream().min(Comparator.comparing(UserSubscription::getNextBillingDate)).orElse(null);
        model.addAttribute("nextBillingSubscription", upcoming);
        model.addAttribute("nextBillingDate", upcoming == null ? null : upcoming.getNextBillingDate());
        model.addAttribute("subscriptionForm", form);
        model.addAttribute("routes", com.whtngml.subscription_cancel_guide.domain.PaymentRoute.values());
        model.addAttribute("periods", com.whtngml.subscription_cancel_guide.domain.BillingPeriod.values());
    }
}
