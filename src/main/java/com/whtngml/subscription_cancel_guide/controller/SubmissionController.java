package com.whtngml.subscription_cancel_guide.controller;

import com.whtngml.subscription_cancel_guide.ai.AiPreviewRateLimiter;
import com.whtngml.subscription_cancel_guide.ai.AiStepsJson;
import com.whtngml.subscription_cancel_guide.ai.StepParseException;
import com.whtngml.subscription_cancel_guide.ai.StepParser;
import com.whtngml.subscription_cancel_guide.domain.GuideDevice;
import com.whtngml.subscription_cancel_guide.domain.GuideMode;
import com.whtngml.subscription_cancel_guide.domain.IconImage;
import com.whtngml.subscription_cancel_guide.domain.PaymentRoute;
import com.whtngml.subscription_cancel_guide.dto.AiStep;
import com.whtngml.subscription_cancel_guide.dto.AiStepsResult;
import com.whtngml.subscription_cancel_guide.dto.SubmissionForm;
import com.whtngml.subscription_cancel_guide.service.IconService;
import com.whtngml.subscription_cancel_guide.service.IconValidationException;
import com.whtngml.subscription_cancel_guide.service.ScreenshotValidationException;
import com.whtngml.subscription_cancel_guide.service.SubmissionScreenshotProcessor;
import com.whtngml.subscription_cancel_guide.service.SubmissionService;
import com.whtngml.subscription_cancel_guide.service.SubmitRateLimiter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

import static org.springframework.util.StringUtils.hasText;

@Controller
@RequiredArgsConstructor
public class SubmissionController {

    private final SubmissionService submissionService;
    private final StepParser stepParser;
    private final AiStepsJson aiStepsJson;
    private final AiPreviewRateLimiter rateLimiter;
    private final IconService iconService;
    private final SubmitRateLimiter submitRateLimiter;
    private final SubmissionScreenshotProcessor screenshotProcessor;

    @ModelAttribute("aiAvailable")
    public boolean aiAvailable() {
        return stepParser.isAvailable();
    }

    @ModelAttribute("aiProviderName")
    public String aiProviderName() {
        return stepParser.providerName();
    }

    // 검색 결과가 없을 때 /submit?name=검색어 로 들어오면 서비스 이름을 미리 채운다
    @ModelAttribute("guideModes")
    public GuideMode[] guideModes() { return GuideMode.values(); }

    @ModelAttribute("paymentRoutes")
    public PaymentRoute[] paymentRoutes() { return PaymentRoute.values(); }

    @ModelAttribute("guideDevices")
    public GuideDevice[] guideDevices() { return GuideDevice.values(); }

    @GetMapping({"/submit", "/services/report"})
    public String form(@RequestParam(required = false) String name,
                       @RequestParam(required = false) GuideMode mode,
                       @RequestParam(required = false) PaymentRoute route, Model model) {
        SubmissionForm form = new SubmissionForm();
        form.setServiceName(name);
        form.setGuideMode(mode);
        form.setPaymentRoute(route);
        form.setGuideContextRequired(true);
        model.addAttribute("form", form);
        return "submit";
    }

    // AI로 글을 단계로 나눠 휴대폰 도식으로 미리 보여 준다. 저장은 하지 않는다.
    @PostMapping("/submit/preview")
    public String preview(@Valid @ModelAttribute("form") SubmissionForm form, BindingResult bindingResult,
                          HttpServletRequest request, Model model) {
        form.setAiStepsJson(null);
        boolean retainsFiles = "true".equals(request.getHeader("X-Submission-Preview"));
        if (!retainsFiles) {
            markReselect(form, model);
            if (form.getIconFile() != null && !form.getIconFile().isEmpty()) {
                model.addAttribute("reselectIcon", true);
            }
        }
        checkInput(form, bindingResult);
        if (bindingResult.hasErrors()) {
            return "submit";
        }
        if (!stepParser.isAvailable()) {
            model.addAttribute("aiError", "지금은 AI 미리보기를 쓸 수 없어요. 글만 보내도 괜찮아요.");
            return "submit";
        }
        if (!rateLimiter.tryAcquire(request.getRemoteAddr())) {
            model.addAttribute("aiError", "AI 미리보기는 1시간에 10번까지 쓸 수 있어요. 글만 보내도 괜찮아요.");
            return "submit";
        }

        List<byte[]> screenshots = processScreenshots(form, bindingResult);
        if (bindingResult.hasErrors()) {
            return "submit";
        }

        try {
            String serviceName = form.getServiceName().strip();
            String rawText = form.getRawText().strip();
            if (form.hasGuideContext()) {
                rawText = "[제보 환경: " + form.getGuideMode().getLabel() + " / "
                        + form.getPaymentRoute().getGuideLabel() + " / "
                        + form.getGuideDevice().getLabel() + "]\n" + rawText;
            }
            AiStepsResult result = screenshots.isEmpty() ? stepParser.parse(serviceName, rawText)
                    : stepParser.parse(serviceName, rawText, screenshots);
            if (screenshots.isEmpty() || retainsFiles) {
                form.setAiStepsJson(aiStepsJson.write(result));
            }
            model.addAttribute("aiSteps", result.steps().stream().map(AiStep::toForm).toList());
        } catch (StepParseException e) {
            model.addAttribute("aiError", e.getMessage());
        }
        return "submit";
    }

    @PostMapping("/submit")
    public String submit(@Valid @ModelAttribute("form") SubmissionForm form, BindingResult bindingResult,
                         HttpServletRequest request, Model model) {
        markReselect(form, model);
        checkInput(form, bindingResult);
        if (!bindingResult.hasErrors() && !submitRateLimiter.tryAcquire(request.getRemoteAddr())) {
            form.setAiStepsJson(null);
            model.addAttribute("aiError", "제보는 1시간에 10번까지 보낼 수 있어요. 잠시 뒤 다시 보내 주세요.");
            return "submit";
        }
        List<byte[]> screenshots = bindingResult.hasErrors() ? List.of() : processScreenshots(form, bindingResult);
        IconImage icon = null;
        if (!bindingResult.hasErrors()) {
            try {
                icon = iconService.store(form.getIconFile()).orElse(null);
            } catch (IconValidationException e) {
                bindingResult.rejectValue("iconFile", "icon", e.getMessage());
            }
        }
        if (bindingResult.hasErrors()) {
            form.setAiStepsJson(null);
            return "submit";
        }

        submissionService.submit(form, icon, screenshots);
        return "redirect:/submit/done";
    }

    @GetMapping("/submit/done")
    public String done() {
        return "submit-done";
    }

    private List<byte[]> processScreenshots(SubmissionForm form, BindingResult bindingResult) {
        try {
            return screenshotProcessor.process(form.getScreenshots());
        } catch (ScreenshotValidationException e) {
            bindingResult.rejectValue("screenshots", "screenshot", e.getMessage());
            return List.of();
        }
    }

    private void markReselect(SubmissionForm form, Model model) {
        if (form.getScreenshots().stream().anyMatch(file -> !file.isEmpty() || hasText(file.getOriginalFilename()))) {
            model.addAttribute("reselectScreenshots", true);
        }
    }

    private void checkInput(SubmissionForm form, BindingResult bindingResult) {
        if (form.needsGuideContext()) {
            if (form.getGuideMode() == null && !bindingResult.hasFieldErrors("guideMode")) {
                bindingResult.rejectValue("guideMode", "required", "해지 또는 환불을 선택해 주세요.");
            }
            if (form.getPaymentRoute() == null && !bindingResult.hasFieldErrors("paymentRoute")) {
                bindingResult.rejectValue("paymentRoute", "required", "결제한 곳을 선택해 주세요.");
            }
            if (form.getGuideDevice() == null && !bindingResult.hasFieldErrors("guideDevice")) {
                bindingResult.rejectValue("guideDevice", "required", "안내에 사용한 기기를 선택해 주세요.");
            }
        }
        if (!bindingResult.hasFieldErrors("rawText") && form.hasTemplateLeft()) {
            bindingResult.rejectValue("rawText", "template", "괄호 안을 실제 내용으로 바꿔 주세요.");
        }
    }
}
