package com.whtngml.subscription_cancel_guide.controller;

import com.whtngml.subscription_cancel_guide.service.StepCaptureException;
import com.whtngml.subscription_cancel_guide.service.StepCaptureService;
import com.whtngml.subscription_cancel_guide.service.SubmissionService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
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
 * 제보 검토 중 "이 캡처로 보여 주기": 가린 캡처 위에 누를 곳을 그리고 개인정보를 확인하면 계획으로 저장한다.
 * 안내용 이미지는 승인할 때 만든다 (설계 2026-12-09-step-capture-design.md).
 */
@Controller
@RequestMapping("/admin/submissions/{id}/steps/{index}/capture")
@RequiredArgsConstructor
public class AdminStepCaptureController {

    private final StepCaptureService stepCaptures;
    private final SubmissionService submissionService;

    @ModelAttribute("adminMenu")
    public String adminMenu() {
        return "submissions";
    }

    @GetMapping
    public String edit(@PathVariable Long id, @PathVariable int index, Model model) {
        model.addAttribute("capture", stepCaptures.form(id, index));
        model.addAttribute("submission", submissionService.getSubmission(id));
        return "admin/step-capture";
    }

    @PostMapping
    public String save(@PathVariable Long id, @PathVariable int index,
                       @RequestParam(defaultValue = "-1") int x, @RequestParam(defaultValue = "-1") int y,
                       @RequestParam(defaultValue = "0") int width, @RequestParam(defaultValue = "0") int height,
                       @RequestParam(defaultValue = "-1") long version,
                       @RequestParam(defaultValue = "false") boolean confirmed,
                       RedirectAttributes redirectAttributes) {
        try {
            stepCaptures.savePlan(id, index, x, y, width, height, version, confirmed);
            redirectAttributes.addFlashAttribute("message", "이 단계는 실제 캡처로 보여 줘요. 승인할 때 안내용 이미지가 만들어져요.");
            return "redirect:/admin/submissions/" + id;
        } catch (StepCaptureException e) {
            redirectAttributes.addFlashAttribute("error", e.getMessage());
            return "redirect:/admin/submissions/" + id + "/steps/" + index + "/capture";
        }
    }

    @GetMapping("/preview")
    public ResponseEntity<byte[]> preview(@PathVariable Long id, @PathVariable int index) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .contentType(MediaType.IMAGE_JPEG)
                .body(stepCaptures.preview(id, index));
    }

    @PostMapping("/remove")
    public String remove(@PathVariable Long id, @PathVariable int index, RedirectAttributes redirectAttributes) {
        stepCaptures.removePlan(id, index);
        redirectAttributes.addFlashAttribute("message", "이 단계는 그림으로 보여 줘요.");
        return "redirect:/admin/submissions/" + id;
    }
}
