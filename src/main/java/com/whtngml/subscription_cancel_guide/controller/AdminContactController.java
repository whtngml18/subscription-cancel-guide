package com.whtngml.subscription_cancel_guide.controller;

import com.whtngml.subscription_cancel_guide.domain.ContactStatus;
import com.whtngml.subscription_cancel_guide.service.ContactInquiryService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller @RequiredArgsConstructor @RequestMapping("/admin/contacts")
public class AdminContactController {
    private final ContactInquiryService inquiries;
    @GetMapping public String list(Model model) {
        model.addAttribute("inquiries", inquiries.all());
        model.addAttribute("statuses", ContactStatus.values());
        return "admin/contacts";
    }
    @GetMapping("/{id}") public String detail(@PathVariable Long id, Model model) {
        model.addAttribute("inquiry", inquiries.get(id));
        model.addAttribute("statuses", ContactStatus.values());
        return "admin/contact";
    }
    @PostMapping("/{id}/status") public String status(@PathVariable Long id, @RequestParam ContactStatus status) {
        inquiries.setStatus(id, status);
        return "redirect:/admin/contacts/" + id;
    }
}
