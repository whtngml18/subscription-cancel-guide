package com.whtngml.subscription_cancel_guide.controller;

import com.whtngml.subscription_cancel_guide.mask.MaskEditException;
import com.whtngml.subscription_cancel_guide.mask.ScreenshotMasker;
import com.whtngml.subscription_cancel_guide.service.SubmissionService;
import lombok.RequiredArgsConstructor;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * 제보 캡처 "가리기 고치기" 화면. 관리자는 네모를 더할 수만 있고,
 * 빼는 것은 서버가 OCR·AI로 다시 확인해 개인정보가 아닐 때만이다 (설계 2026-12-09-screenshot-auto-mask-design.md 5.2).
 */
@Controller
@RequestMapping("/admin/submissions/{id}/screenshots/{order}/masks")
@RequiredArgsConstructor
public class AdminScreenshotMaskController {

    private static final String AGAIN = "자동으로 다시 찾을게요. 1~2분 뒤 새로고침해 주세요.";
    private static final String STALE = "다른 곳에서 먼저 바뀌었어요. 새로고침한 뒤 다시 해 주세요.";

    private final ScreenshotMasker masker;
    private final SubmissionService submissionService;

    @ModelAttribute("adminMenu")
    public String adminMenu() {
        return "submissions";
    }

    @GetMapping
    public String edit(@PathVariable Long id, @PathVariable int order, Model model) {
        model.addAttribute("submission", submissionService.getSubmission(id));
        model.addAttribute("view", masker.view(id, order));
        return "admin/screenshot-masks";
    }

    @PostMapping("/add")
    public String add(@PathVariable Long id, @PathVariable int order,
                      @RequestParam int x, @RequestParam int y, @RequestParam int width, @RequestParam int height,
                      RedirectAttributes redirectAttributes) {
        return guarded(id, order, redirectAttributes, () -> {
            try {
                masker.addManual(id, order, x, y, width, height);
                redirectAttributes.addFlashAttribute("message", "네모를 더했어요.");
            } catch (MaskEditException e) {
                redirectAttributes.addFlashAttribute("error", e.getMessage());
            }
        });
    }

    @PostMapping("/{index}/verify")
    public String verify(@PathVariable Long id, @PathVariable int order, @PathVariable int index,
                         RedirectAttributes redirectAttributes) {
        return guarded(id, order, redirectAttributes, () -> {
            switch (masker.verify(id, order, index)) {
                case REMOVED -> redirectAttributes.addFlashAttribute("message", "개인정보가 아니라서 네모를 뺐어요.");
                case KEPT -> redirectAttributes.addFlashAttribute("error", "개인정보로 보여서 가린 채로 둘게요.");
                case OCR_UNAVAILABLE -> redirectAttributes.addFlashAttribute("error",
                        "지금은 글자 확인 프로그램을 쓸 수 없어서 가린 채로 둘게요.");
            }
        });
    }

    @PostMapping("/redetect")
    public String redetect(@PathVariable Long id, @PathVariable int order, RedirectAttributes redirectAttributes) {
        return guarded(id, order, redirectAttributes, () -> {
            masker.redetect(id, order);
            redirectAttributes.addFlashAttribute("message", AGAIN);
        });
    }

    @PostMapping("/retry")
    public String retry(@PathVariable Long id, @PathVariable int order, RedirectAttributes redirectAttributes) {
        return guarded(id, order, redirectAttributes, () -> {
            masker.retry(id, order);
            redirectAttributes.addFlashAttribute("message", AGAIN);
        });
    }

    // 다른 탭이나 뒤에서 처리하는 작업이 먼저 저장했으면(판이 다르면) 아무것도 바꾸지 않고 새로고침을 안내한다
    private String guarded(Long id, int order, RedirectAttributes redirectAttributes, Runnable action) {
        try {
            action.run();
        } catch (ObjectOptimisticLockingFailureException e) {
            redirectAttributes.addFlashAttribute("error", STALE);
        }
        return back(id, order);
    }

    private static String back(Long id, int order) {
        return "redirect:/admin/submissions/" + id + "/screenshots/" + order + "/masks";
    }
}
