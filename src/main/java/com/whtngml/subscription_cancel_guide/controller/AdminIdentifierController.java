package com.whtngml.subscription_cancel_guide.controller;

import com.whtngml.subscription_cancel_guide.domain.IdentifierKind;
import com.whtngml.subscription_cancel_guide.service.ServiceIdentifierService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

// 관리자: 서비스를 기기에서 알아보는 값(앱 패키지·사이트 주소 등) 관리
@Controller
@RequestMapping("/admin/guides/{id}/identifiers")
@RequiredArgsConstructor
public class AdminIdentifierController {

    private final ServiceIdentifierService identifiers;

    @ModelAttribute("adminMenu")
    public String adminMenu() {
        return "guides";
    }

    @GetMapping
    public String list(@PathVariable Long id, Model model) {
        model.addAttribute("subscription", identifiers.subscription(id));
        model.addAttribute("identifiers", identifiers.list(id));
        model.addAttribute("kinds", IdentifierKind.values());
        return "admin/identifiers";
    }

    @PostMapping
    public String add(@PathVariable Long id, @RequestParam(required = false) IdentifierKind kind,
                      @RequestParam(defaultValue = "") String value, RedirectAttributes redirectAttributes) {
        try {
            identifiers.add(id, kind, value);
            redirectAttributes.addFlashAttribute("message", "식별자를 추가했어요.");
        } catch (IllegalArgumentException e) {
            redirectAttributes.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/guides/" + id + "/identifiers";
    }

    @PostMapping("/{identifierId}/delete")
    public String delete(@PathVariable Long id, @PathVariable Long identifierId, RedirectAttributes redirectAttributes) {
        identifiers.delete(id, identifierId);
        redirectAttributes.addFlashAttribute("message", "식별자를 지웠어요.");
        return "redirect:/admin/guides/" + id + "/identifiers";
    }
}
