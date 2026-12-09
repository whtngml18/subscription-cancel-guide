package com.whtngml.subscription_cancel_guide.controller;

import com.whtngml.subscription_cancel_guide.ai.StepParseException;
import com.whtngml.subscription_cancel_guide.domain.IconImage;
import com.whtngml.subscription_cancel_guide.domain.Submission;
import com.whtngml.subscription_cancel_guide.domain.SubmissionScreenshot;
import com.whtngml.subscription_cancel_guide.dto.AiStep;
import com.whtngml.subscription_cancel_guide.mask.ScreenshotMasker;
import com.whtngml.subscription_cancel_guide.service.IconService;
import com.whtngml.subscription_cancel_guide.service.IconValidationException;
import com.whtngml.subscription_cancel_guide.dto.SubscriptionForm;
import com.whtngml.subscription_cancel_guide.repository.CategoryRepository;
import com.whtngml.subscription_cancel_guide.service.CategoryService;
import com.whtngml.subscription_cancel_guide.service.GuideAdminService;
import com.whtngml.subscription_cancel_guide.service.SubmissionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDate;

@Controller
@RequestMapping("/admin/submissions")
@RequiredArgsConstructor
public class AdminSubmissionController {

    // 머리글에서 지금 보고 있는 메뉴 표시
    @ModelAttribute("adminMenu")
    public String adminMenu() {
        return "submissions";
    }

    private final IconService iconService;

    private static final int PAGE_SIZE = 10;

    private final SubmissionService submissionService;
    private final GuideAdminService guideAdminService;
    private final CategoryRepository categoryRepository;
    private final CategoryService categoryService;
    private final ScreenshotMasker screenshotMasker;
    private final com.whtngml.subscription_cancel_guide.service.StepCaptureService stepCaptures;

    // ---------- 검토 대기 목록 ----------

    @GetMapping
    public String list(@RequestParam(defaultValue = "0") int page, Model model) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), PAGE_SIZE, Sort.by(Sort.Direction.DESC, "createdAt"));
        model.addAttribute("page", submissionService.getPendingPage(pageable));
        return "admin/submissions";
    }

    // ---------- 제보 상세 ----------

    @GetMapping("/{id}")
    public String detail(@PathVariable Long id, Model model) {
        Submission submission = submissionService.getSubmission(id);
        SubscriptionForm form = new SubscriptionForm();
        form.setName(submission.getServiceName());
        form.setVerifiedAt(LocalDate.now());
        model.addAttribute("form", form);
        return showDetail(submission, model);
    }

    // 원본은 보내지 않는다. 개인정보를 회색 네모로 가린 그림만 (가리기 전이면 404)
    @GetMapping("/{id}/screenshots/{order}")
    public ResponseEntity<byte[]> screenshot(@PathVariable Long id, @PathVariable int order) {
        byte[] jpeg = screenshotMasker.maskedImage(id, order);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .contentType(MediaType.parseMediaType(SubmissionScreenshot.CONTENT_TYPE))
                .body(jpeg);
    }

    // ---------- 승인 ----------

    @PostMapping("/{id}/approve")
    public String approveAsNew(@PathVariable Long id,
                               @Valid @ModelAttribute("form") SubscriptionForm form,
                               BindingResult bindingResult,
                               @RequestParam(defaultValue = "false") boolean importAiSteps,
                               @RequestParam(defaultValue = "false") boolean importDetails,
                               @RequestParam(defaultValue = "false") boolean importIcon,
                               Model model,
                               RedirectAttributes redirectAttributes) {
        Submission submission = submissionService.getSubmission(id);
        categoryService.checkChoice(form, bindingResult);
        if (!bindingResult.hasFieldErrors("slug") && guideAdminService.isSlugTaken(form.getSlug(), null)) {
            bindingResult.rejectValue("slug", "duplicate", "이미 쓰고 있는 slug예요.");
        }
        IconImage uploadedIcon = null;
        if (!bindingResult.hasErrors()) {
            try {
                uploadedIcon = iconService.store(form.getIconFile()).orElse(null);
            } catch (IconValidationException e) {
                bindingResult.rejectValue("iconFile", "icon", e.getMessage());
            }
        }
        if (bindingResult.hasErrors()) {
            return showDetail(submission, model);
        }

        var result = submissionService.approveAsNew(id, form, uploadedIcon,
                importAiSteps, importDetails, importIcon);
        Long subscriptionId = result.subscriptionId();
        redirectAttributes.addFlashAttribute("message",
                approvalMessage(submission, importAiSteps) + skippedMessage(result.skippedCaptures()));
        if (submission.hasGuideContext()) return "redirect:/admin/guides/" + subscriptionId + "/payment-guides";
        return "redirect:/admin/guides/" + subscriptionId + "/edit";
    }

    @PostMapping("/{id}/approve-existing")
    public String approveToExisting(@PathVariable Long id,
                                    @RequestParam(defaultValue = "false") boolean importAiSteps,
                                    @RequestParam(defaultValue = "false") boolean importDetails,
                                    @RequestParam(defaultValue = "false") boolean importIcon,
                                    RedirectAttributes redirectAttributes) {
        Submission submission = submissionService.getSubmission(id);
        var result = submissionService.approveToExisting(id, importAiSteps, importDetails, importIcon);
        Long subscriptionId = result.subscriptionId();
        redirectAttributes.addFlashAttribute("message",
                approvalMessage(submission, importAiSteps) + skippedMessage(result.skippedCaptures()));
        if (submission.hasGuideContext()) return "redirect:/admin/guides/" + subscriptionId + "/payment-guides";
        return "redirect:/admin/guides/" + subscriptionId + "/edit";
    }

    private static String skippedMessage(int skippedCaptures) {
        return skippedCaptures > 0
                ? " 캡처 " + skippedCaptures + "개는 가린 곳이 바뀌어 다시 확인이 필요해서 빼고 승인했어요."
                : "";
    }

    private String approvalMessage(Submission submission, boolean importSteps) {
        if (submission.hasGuideContext()) {
            return importSteps ? "제보를 승인하고 결제처와 기기에 맞는 안내에 반영했어요."
                    : "제보를 승인했어요. 결제처와 기기에 맞는 안내는 수정 화면에서 추가할 수 있어요.";
        }
        return importSteps && submission.getAiStepsJson() != null
                ? "제보를 승인하고 AI 단계를 가져왔어요. 제보 원문과 비교해 주세요."
                : "제보를 승인했어요. 제보 원문을 보고 해지 단계를 확인해 주세요.";
    }

    // ---------- 안내 그림 만들기 (AI) ----------

    @PostMapping("/{id}/ai-steps")
    public String generatePicture(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        if (!submissionService.pictureAvailable()) {
            redirectAttributes.addFlashAttribute("error", "AI 연결이 설정되지 않아 그림을 만들 수 없어요. 단계를 직접 입력해 주세요.");
        } else {
            try {
                int skipped = submissionService.generatePicture(id);
                String message = "단계와 안내 그림을 만들었어요. 제보 원문과 맞는지 확인해 주세요.";
                if (skipped > 0) message += " 가리기가 끝나지 않은 캡처 " + skipped + "장은 빼고 만들었어요.";
                redirectAttributes.addFlashAttribute("message", message);
            } catch (StepParseException e) {
                redirectAttributes.addFlashAttribute("error", e.getMessage());
            }
        }
        return "redirect:/admin/submissions/" + id;
    }

    // ---------- 반려 ----------

    @PostMapping("/{id}/reject")
    public String reject(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        submissionService.reject(id);
        redirectAttributes.addFlashAttribute("message", "제보를 반려했어요.");
        return "redirect:/admin/submissions";
    }

    private String showDetail(Submission submission, Model model) {
        model.addAttribute("submission", submission);
        var reviewSteps = submissionService.getReviewSteps(submission);
        model.addAttribute("reviewSteps", reviewSteps);
        model.addAttribute("aiSteps", reviewSteps.stream().map(AiStep::toForm).toList());
        model.addAttribute("screenshotOrders", submissionService.getScreenshotOrders(submission.getId()));
        model.addAttribute("screenshotViews", screenshotMasker.views(submission.getId()));
        model.addAttribute("stalePlans", stepCaptures.stalePlans(submission));
        model.addAttribute("pictureAvailable", submissionService.pictureAvailable());
        model.addAttribute("sameName", submissionService.findSameNameSubscription(submission).orElse(null));
        model.addAttribute("categories", categoryRepository.findAll(Sort.by("id")));
        return "admin/submission";
    }
}
