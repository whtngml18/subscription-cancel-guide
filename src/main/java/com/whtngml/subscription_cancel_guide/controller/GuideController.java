package com.whtngml.subscription_cancel_guide.controller;

import com.whtngml.subscription_cancel_guide.service.PlatformRouteGuides;

import com.whtngml.subscription_cancel_guide.domain.GuideStep;
import com.whtngml.subscription_cancel_guide.domain.GuideDevice;
import com.whtngml.subscription_cancel_guide.domain.PaymentRoute;
import com.whtngml.subscription_cancel_guide.service.PaymentGuideService;
import com.whtngml.subscription_cancel_guide.domain.Subscription;
import com.whtngml.subscription_cancel_guide.dto.GuideSummary;
import com.whtngml.subscription_cancel_guide.repository.GuideStepRepository;
import com.whtngml.subscription_cancel_guide.repository.SubscriptionRepository;
import com.whtngml.subscription_cancel_guide.repository.SubscriptionPlanRepository;
import com.whtngml.subscription_cancel_guide.service.FeedbackService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.EnumMap;

@Controller
@RequiredArgsConstructor
public class GuideController {

    private final PlatformRouteGuides platformRouteGuides;
    private final SubscriptionRepository subscriptionRepository;
    private final GuideStepRepository guideStepRepository;
    private final FeedbackService feedbackService;
    private final com.whtngml.subscription_cancel_guide.repository.PaymentGuideRepository paymentGuideRepository;
    private final SubscriptionPlanRepository subscriptionPlanRepository;
    private final PaymentGuideService paymentGuideService;

    @GetMapping("/guide/{slug}")
    public String guide(@PathVariable String slug, Model model) {
        Subscription subscription = findSubscription(slug);

        List<GuideStep> steps = guideStepRepository.findAllBySubscriptionOrderByStepOrderAsc(subscription);

        model.addAttribute("subscription", subscription);
        model.addAttribute("paymentRoutes", com.whtngml.subscription_cancel_guide.domain.PaymentRoute.values());
        model.addAttribute("plans", subscriptionPlanRepository.findAllBySubscription_IdOrderById(subscription.getId()).stream()
                .filter(com.whtngml.subscription_cancel_guide.domain.SubscriptionPlan::isActive).toList());
        model.addAttribute("steps", steps);
        model.addAttribute("summary", GuideSummary.of(steps, subscription.getChannels()));
        model.addAttribute("channelText", GuideSummary.channelText(subscription.getChannels()));
        model.addAttribute("feedbackCount", feedbackService.countFor(subscription));
        model.addAttribute("howTo", howTo(subscription, steps));
        List<com.whtngml.subscription_cancel_guide.domain.PaymentGuide> cancelGuides = paymentGuideRepository.findAllBySubscription_IdAndModeOrderByRouteAscIdAsc(subscription.getId(), com.whtngml.subscription_cancel_guide.domain.GuideMode.CANCEL);
        List<com.whtngml.subscription_cancel_guide.domain.PaymentGuide> refundGuides = paymentGuideRepository.findAllBySubscription_IdAndModeOrderByRouteAscIdAsc(subscription.getId(), com.whtngml.subscription_cancel_guide.domain.GuideMode.REFUND);
        model.addAttribute("cancelGuides", cancelGuides);
        model.addAttribute("refundGuides", refundGuides);
        var illustrations = paymentGuideService.illustrations(cancelGuides);
        illustrations.putAll(paymentGuideService.illustrations(refundGuides));
        model.addAttribute("paymentGuideIllustrations", illustrations);
        model.addAttribute("legacyWebsiteStepsVisible", !steps.isEmpty() && cancelGuides.stream().noneMatch(guide ->
                guide.getRoute() == PaymentRoute.WEBSITE
                        && (guide.getDevice() == GuideDevice.ANY || guide.getDevice() == GuideDevice.DESKTOP)));
        // 서비스별 안내가 없는 결제처는 공통 안내(예: Google Play)로 채운다
        Map<PaymentRoute, PlatformRouteGuides.CommonGuide> commonCancelGuides = new EnumMap<>(PaymentRoute.class);
        for (PaymentRoute route : PaymentRoute.values()) {
            if (cancelGuides.stream().anyMatch(guide -> guide.getRoute() == route)) continue;
            platformRouteGuides.cancelGuide(route, subscription.getName()).ifPresent(common -> commonCancelGuides.put(route, common));
        }
        model.addAttribute("commonCancelGuides", commonCancelGuides);
        Map<PaymentRoute, Boolean> cancelAvailability = guideAvailability(cancelGuides);
        commonCancelGuides.keySet().forEach(route -> cancelAvailability.put(route, true));
        model.addAttribute("cancelGuideAvailability", cancelAvailability);
        model.addAttribute("refundGuideAvailability", guideAvailability(refundGuides));
        return "guide";
    }

    private Map<com.whtngml.subscription_cancel_guide.domain.PaymentRoute, Boolean> guideAvailability(
            List<com.whtngml.subscription_cancel_guide.domain.PaymentGuide> guides) {
        Map<com.whtngml.subscription_cancel_guide.domain.PaymentRoute, Boolean> availability = new EnumMap<>(com.whtngml.subscription_cancel_guide.domain.PaymentRoute.class);
        for (com.whtngml.subscription_cancel_guide.domain.PaymentRoute route : com.whtngml.subscription_cancel_guide.domain.PaymentRoute.values()) {
            availability.put(route, guides.stream().anyMatch(guide -> guide.getRoute() == route));
        }
        return availability;
    }

    // "이 방법이 맞았어요 / 달라요" 버튼
    @PostMapping("/guide/{slug}/feedback")
    public String feedback(@PathVariable String slug,
                           @RequestParam boolean helpful,
                           RedirectAttributes redirectAttributes) {
        feedbackService.save(findSubscription(slug), helpful);
        redirectAttributes.addFlashAttribute("feedbackDone", true);
        return "redirect:/guide/" + slug + "#feedback";
    }

    // 검색엔진이 해지 단계를 알아보도록 schema.org HowTo 구조화 데이터를 만든다 (화면에서 JSON-LD로 출력)
    private Map<String, Object> howTo(Subscription subscription, List<GuideStep> steps) {
        List<Map<String, Object>> howToSteps = steps.stream()
                .map(step -> {
                    Map<String, Object> howToStep = new LinkedHashMap<>();
                    howToStep.put("@type", "HowToStep");
                    howToStep.put("position", step.getStepOrder());
                    howToStep.put("name", "[" + step.getScreenName() + "] " + step.getTargetLabel());
                    howToStep.put("text", step.getDescription() != null ? step.getDescription()
                            : step.getScreenName() + " 화면에서 " + step.getTargetLabel() + "을(를) 눌러요.");
                    return howToStep;
                })
                .toList();

        Map<String, Object> howTo = new LinkedHashMap<>();
        howTo.put("@context", "https://schema.org");
        howTo.put("@type", "HowTo");
        howTo.put("name", subscription.getName() + " 해지 방법");
        howTo.put("step", howToSteps);
        return howTo;
    }

    private Subscription findSubscription(String slug) {
        return subscriptionRepository.findBySlug(slug)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }
}
