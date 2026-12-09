package com.whtngml.subscription_cancel_guide.controller;

import com.whtngml.subscription_cancel_guide.domain.GuideStep;
import com.whtngml.subscription_cancel_guide.domain.IconImage;
import com.whtngml.subscription_cancel_guide.domain.Subscription;
import com.whtngml.subscription_cancel_guide.service.GuideListService;
import com.whtngml.subscription_cancel_guide.service.IconService;
import com.whtngml.subscription_cancel_guide.service.IconValidationException;
import com.whtngml.subscription_cancel_guide.dto.GuideStepForm;
import com.whtngml.subscription_cancel_guide.dto.PhoneRows;
import com.whtngml.subscription_cancel_guide.dto.ScreenSpec;
import com.whtngml.subscription_cancel_guide.dto.SubscriptionForm;
import com.whtngml.subscription_cancel_guide.repository.CategoryRepository;
import com.whtngml.subscription_cancel_guide.repository.SubscriptionRepository;
import com.whtngml.subscription_cancel_guide.service.CategoryService;
import com.whtngml.subscription_cancel_guide.service.FeedbackService;
import com.whtngml.subscription_cancel_guide.service.GuideAdminService;
import com.whtngml.subscription_cancel_guide.service.ServiceScreenService;
import com.whtngml.subscription_cancel_guide.service.SubmissionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/admin/guides")
@RequiredArgsConstructor
public class AdminGuideController {

    // 머리글에서 지금 보고 있는 메뉴 표시
    @ModelAttribute("adminMenu")
    public String adminMenu() {
        return "guides";
    }

    private final IconService iconService;
    private final GuideListService guideListService;

    private final SubscriptionRepository subscriptionRepository;
    private final CategoryRepository categoryRepository;
    private final GuideAdminService guideAdminService;
    private final CategoryService categoryService;
    private final FeedbackService feedbackService;
    private final SubmissionService submissionService;
    private final ServiceScreenService serviceScreenService;

    // ---------- 서비스 목록 ----------

    @GetMapping
    public String list(@RequestParam(defaultValue = "") String q, Model model) {
        // 서비스가 수십 개 수준이라 전부 읽어 이름으로 거른다
        String keyword = q.strip().toLowerCase();
        model.addAttribute("subscriptions", subscriptionRepository.findAll(Sort.by("name")).stream()
                .filter(s -> keyword.isEmpty() || s.getName().toLowerCase().contains(keyword))
                .toList());
        model.addAttribute("q", q.strip());
        model.addAttribute("stepCounts", guideListService.stepCounts());
        model.addAttribute("feedbackCounts", feedbackService.countAllBySubscription());
        return "admin/guides";
    }

    // ---------- 서비스 등록 ----------

    @GetMapping("/new")
    public String newSubscriptionForm(@RequestParam(required = false) String name, Model model) {
        // 검색 누락 화면의 "새 서비스 등록"에서 오면 검색어를 이름 칸에 미리 채운다
        SubscriptionForm form = new SubscriptionForm();
        if (name != null && !name.isBlank()) form.setName(name.strip());
        model.addAttribute("form", form);
        return showSubscriptionForm(null, model);
    }

    @PostMapping("/new")
    public String createSubscription(@Valid @ModelAttribute("form") SubscriptionForm form,
                                     BindingResult bindingResult,
                                     Model model,
                                     RedirectAttributes redirectAttributes) {
        categoryService.checkChoice(form, bindingResult);
        checkSlug(form, null, bindingResult);
        IconImage icon = storeIcon(form, bindingResult);
        if (bindingResult.hasErrors()) {
            return showSubscriptionForm(null, model);
        }

        Long id = guideAdminService.createSubscription(form, icon);
        redirectAttributes.addFlashAttribute("message", "서비스를 등록했어요. 이제 해지 단계를 추가하세요.");
        return "redirect:/admin/guides/" + id + "/edit";
    }

    // ---------- 서비스 수정 ----------

    @GetMapping("/{id}/edit")
    public String editSubscriptionForm(@PathVariable Long id, Model model) {
        Subscription subscription = guideAdminService.getSubscription(id);
        model.addAttribute("form", SubscriptionForm.from(subscription));
        return showSubscriptionForm(subscription, model);
    }

    @PostMapping("/{id}/edit")
    public String updateSubscription(@PathVariable Long id,
                                     @Valid @ModelAttribute("form") SubscriptionForm form,
                                     BindingResult bindingResult,
                                     Model model,
                                     RedirectAttributes redirectAttributes) {
        Subscription subscription = guideAdminService.getSubscription(id);
        categoryService.checkChoice(form, bindingResult);
        checkSlug(form, id, bindingResult);
        IconImage icon = storeIcon(form, bindingResult);
        if (bindingResult.hasErrors()) {
            return showSubscriptionForm(subscription, model);
        }

        guideAdminService.updateSubscription(id, form, icon);
        redirectAttributes.addFlashAttribute("message", "서비스 정보를 저장했어요.");
        return "redirect:/admin/guides/" + id + "/edit";
    }

    // ---------- 서비스 삭제 ----------

    @PostMapping("/{id}/delete")
    public String deleteSubscription(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        String name = guideAdminService.getSubscription(id).getName();
        guideAdminService.deleteSubscription(id);
        redirectAttributes.addFlashAttribute("message", "'" + name + "'을(를) 삭제했어요.");
        return "redirect:/admin/guides";
    }

    // ---------- 해지 단계 등록 ----------

    @GetMapping("/{id}/steps/new")
    public String newStepForm(@PathVariable Long id, Model model) {
        Subscription subscription = guideAdminService.getSubscription(id);
        GuideStepForm form = new GuideStepForm();
        form.setStepOrder(guideAdminService.getSteps(subscription).size() + 1);
        model.addAttribute("form", form);
        return showStepForm(subscription, null, model);
    }

    @PostMapping("/{id}/steps/new")
    public String createStep(@PathVariable Long id,
                             @Valid @ModelAttribute("form") GuideStepForm form,
                             BindingResult bindingResult,
                             Model model,
                             RedirectAttributes redirectAttributes) {
        Subscription subscription = guideAdminService.getSubscription(id);
        checkStepOrder(id, form, null, bindingResult);
        checkScreenSpec(form, bindingResult);
        if (bindingResult.hasErrors()) {
            return showStepForm(subscription, null, model);
        }

        guideAdminService.createStep(id, form);
        redirectAttributes.addFlashAttribute("message", form.getStepOrder() + "단계를 추가했어요.");
        return "redirect:/admin/guides/" + id + "/edit";
    }

    // ---------- 해지 단계 수정 ----------

    @GetMapping("/{id}/steps/{stepId}/edit")
    public String editStepForm(@PathVariable Long id, @PathVariable Long stepId, Model model) {
        Subscription subscription = guideAdminService.getSubscription(id);
        GuideStep step = guideAdminService.getStep(id, stepId);
        model.addAttribute("form", GuideStepForm.from(step));
        return showStepForm(subscription, stepId, model);
    }

    // ---------- 서비스 화면 모음 (설계 2026-12-09-service-screen-collection-design.md) ----------

    // DB에 저장된 단계 그림을 모음에 넣는다. 같은 화면이 다르면 두 그림을 나란히 보여 주고 overwrite로 다시 받는다.
    @PostMapping("/{id}/steps/{stepId}/save-screen")
    public String saveScreen(@PathVariable Long id, @PathVariable Long stepId,
                             @RequestParam(defaultValue = "false") boolean overwrite,
                             Model model, RedirectAttributes redirectAttributes) {
        ServiceScreenService.SaveResult result = serviceScreenService.saveFromStep(id, stepId, overwrite);
        if (result.status() == ServiceScreenService.Status.CONFLICT) {
            model.addAttribute("form", GuideStepForm.from(guideAdminService.getStep(id, stepId)));
            model.addAttribute("screenConflictExisting", result.existing());
            model.addAttribute("screenConflictIncoming", result.incoming());
            model.addAttribute("error", "같은 이름의 화면이 이미 모음에 있어요. 두 그림을 비교해 보세요.");
            return showStepForm(guideAdminService.getSubscription(id), stepId, model);
        }
        redirectAttributes.addFlashAttribute("message",
                result.status() == ServiceScreenService.Status.REPLACED ? "모음 그림을 바꿨어요." : "화면 모음에 저장했어요.");
        return "redirect:/admin/guides/" + id + "/steps/" + stepId + "/edit";
    }

    // 편집기 "모음에서 불러오기": 누를 곳을 단계 버튼으로 옮긴 명세 JSON
    @PostMapping(value = "/{id}/screens/{screenId}/for-step", produces = "application/json")
    @ResponseBody
    public String screenForStep(@PathVariable Long id, @PathVariable Long screenId,
                                @RequestParam(defaultValue = "") String targetLabel) {
        return serviceScreenService.forStep(id, screenId, targetLabel).write();
    }

    @PostMapping("/{id}/screens/{screenId}/delete")
    public String deleteScreen(@PathVariable Long id, @PathVariable Long screenId, RedirectAttributes redirectAttributes) {
        serviceScreenService.delete(id, screenId);
        redirectAttributes.addFlashAttribute("message", "화면 모음에서 지웠어요.");
        return "redirect:/admin/guides/" + id + "/edit";
    }

    @PostMapping("/{id}/steps/{stepId}/edit")
    public String updateStep(@PathVariable Long id,
                             @PathVariable Long stepId,
                             @Valid @ModelAttribute("form") GuideStepForm form,
                             BindingResult bindingResult,
                             Model model,
                             RedirectAttributes redirectAttributes) {
        Subscription subscription = guideAdminService.getSubscription(id);
        guideAdminService.getStep(id, stepId);
        checkStepOrder(id, form, stepId, bindingResult);
        checkScreenSpec(form, bindingResult);
        if (bindingResult.hasErrors()) {
            return showStepForm(subscription, stepId, model);
        }

        guideAdminService.updateStep(id, stepId, form);
        redirectAttributes.addFlashAttribute("message", form.getStepOrder() + "단계를 저장했어요.");
        return "redirect:/admin/guides/" + id + "/edit";
    }

    // ---------- 단계 그림 편집기 (fetch로 부른다) ----------

    // 편집 중인 화면 명세를 실제 안내와 같은 조각(fragments/screen)으로 그린다. 틀리면 이유만 보여 준다.
    @PostMapping("/{id}/steps/preview")
    public String previewScreenSpec(@PathVariable Long id,
                                    @RequestParam(defaultValue = "") String screenSpecJson,
                                    @RequestParam(defaultValue = "") String targetLabel,
                                    Model model) {
        model.addAttribute("color", guideAdminService.getSubscription(id).getBrandColor());
        try {
            ScreenSpec spec = ScreenSpec.read(screenSpecJson);
            model.addAttribute("spec", spec);
            model.addAttribute("specWarning", targetMismatch(spec, targetLabel));
        } catch (IllegalArgumentException e) {
            model.addAttribute("specError", e.getMessage());
        }
        return "admin/step-spec-preview :: preview";
    }

    // 편집기를 처음 켤 때: 단계 값(화면·버튼·위치·다른 메뉴)으로 만든 기본 그림
    @PostMapping(value = "/{id}/steps/default-spec", produces = "application/json")
    @ResponseBody
    public String defaultScreenSpec(@PathVariable Long id,
                                    @RequestParam(defaultValue = "") String screenName,
                                    @RequestParam(defaultValue = "") String targetLabel,
                                    @RequestParam(defaultValue = "") String position,
                                    @RequestParam(defaultValue = "") String otherMenus) {
        guideAdminService.getSubscription(id);
        return ScreenSpec.fromStep(screenName.strip(), targetLabel.strip(), position, PhoneRows.splitMenus(otherMenus),
                ScreenSpec.Frame.PHONE_ANDROID).write();
    }

    // ---------- 실제 캡처 빼기 (설계 2026-12-09-step-capture-design.md) ----------

    @PostMapping("/{id}/steps/{stepId}/remove-capture")
    public String removeCapture(@PathVariable Long id, @PathVariable Long stepId,
                                RedirectAttributes redirectAttributes) {
        guideAdminService.removeCapture(id, stepId);
        redirectAttributes.addFlashAttribute("message", "캡처를 빼고 그림으로 보여 줘요.");
        return "redirect:/admin/guides/" + id + "/steps/" + stepId + "/edit";
    }

    // ---------- 해지 단계 삭제 ----------

    @PostMapping("/{id}/steps/{stepId}/delete")
    public String deleteStep(@PathVariable Long id, @PathVariable Long stepId,
                             RedirectAttributes redirectAttributes) {
        guideAdminService.deleteStep(id, stepId);
        redirectAttributes.addFlashAttribute("message", "단계를 삭제했어요.");
        return "redirect:/admin/guides/" + id + "/edit";
    }

    // ---------- 화면에 필요한 값 담기 ----------

    private String showSubscriptionForm(Subscription subscription, Model model) {
        model.addAttribute("subscription", subscription);
        model.addAttribute("categories", categoryRepository.findAll(Sort.by("id")));
        if (subscription != null) {
            model.addAttribute("steps", guideAdminService.getSteps(subscription));
            model.addAttribute("submissions", submissionService.getApprovedSubmissions(subscription));
            model.addAttribute("screens", serviceScreenService.list(subscription.getId()));
        }
        return "admin/subscription-form";
    }

    private String showStepForm(Subscription subscription, Long stepId, Model model) {
        model.addAttribute("subscription", subscription);
        model.addAttribute("stepId", stepId);
        model.addAttribute("screens", serviceScreenService.list(subscription.getId()));
        // 모음 저장 버튼은 DB에 저장된 단계 그림이 있을 때만 (편집 중인 그림이 아니라)
        model.addAttribute("storedSpec", stepId == null ? null : guideAdminService.getStep(subscription.getId(), stepId).getScreenSpec());
        return "admin/step-form";
    }

    // 다른 칸에 오류가 없을 때만 아이콘을 저장한다. 규칙에 맞지 않으면 아이콘 칸 오류로 보여 준다.
    private IconImage storeIcon(SubscriptionForm form, BindingResult bindingResult) {
        if (bindingResult.hasErrors()) {
            return null;
        }
        try {
            return iconService.store(form.getIconFile()).orElse(null);
        } catch (IconValidationException e) {
            bindingResult.rejectValue("iconFile", "icon", e.getMessage());
            return null;
        }
    }

    private void checkSlug(SubscriptionForm form, Long excludeId, BindingResult bindingResult) {
        if (!bindingResult.hasFieldErrors("slug") && guideAdminService.isSlugTaken(form.getSlug(), excludeId)) {
            bindingResult.rejectValue("slug", "duplicate", "이미 쓰고 있는 slug예요.");
        }
    }

    // 그림 명세는 검사를 통과해야 하고, 누를 곳이 단계의 "누를 버튼"과 같아야 한다 (글과 그림이 다른 버튼을 가리키지 않게)
    private void checkScreenSpec(GuideStepForm form, BindingResult bindingResult) {
        String json = form.getScreenSpecJson();
        if (json == null || json.isBlank() || bindingResult.hasFieldErrors("screenSpecJson")) return;
        try {
            String mismatch = targetMismatch(ScreenSpec.read(json), form.getTargetLabel());
            if (mismatch != null) bindingResult.rejectValue("screenSpecJson", "target", mismatch);
        } catch (IllegalArgumentException e) {
            bindingResult.rejectValue("screenSpecJson", "invalid", e.getMessage());
        }
    }

    private static String targetMismatch(ScreenSpec spec, String targetLabel) {
        String target = targetLabel == null ? "" : targetLabel.strip();
        if (spec.targetLabel().equals(target)) return null;
        return "그림의 누를 곳(" + spec.targetLabel() + ")이 누를 버튼(" + target + ")과 달라요.";
    }

    private void checkStepOrder(Long id, GuideStepForm form, Long excludeStepId, BindingResult bindingResult) {
        if (!bindingResult.hasFieldErrors("stepOrder")
                && guideAdminService.isStepOrderTaken(id, form.getStepOrder(), excludeStepId)) {
            bindingResult.rejectValue("stepOrder", "duplicate", "이미 있는 단계 번호예요.");
        }
    }
}
