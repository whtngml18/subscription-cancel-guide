package com.whtngml.subscription_cancel_guide.controller;

import com.whtngml.subscription_cancel_guide.domain.AppUser;
import com.whtngml.subscription_cancel_guide.domain.ContactCategory;
import com.whtngml.subscription_cancel_guide.dto.ContactInquiryForm;
import com.whtngml.subscription_cancel_guide.dto.ServiceReportForm;
import com.whtngml.subscription_cancel_guide.service.ContactInquiryService;
import com.whtngml.subscription_cancel_guide.service.UserAccountService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller @RequiredArgsConstructor
public class ContactController {
    private final ContactInquiryService inquiries;
    private final UserAccountService accounts;

    @GetMapping("/contact")
    public String form(Authentication authentication, Model model) {
        ContactInquiryForm form = new ContactInquiryForm();
        AppUser user = accountOrNull(authentication);
        if (user != null) form.setReplyEmail(user.getEmail());
        model.addAttribute("contactForm", form);
        model.addAttribute("categories", ContactCategory.values());
        model.addAttribute("signedIn", user != null);
        return "contact";
    }

    @PostMapping("/contact")
    public String submit(Authentication authentication, @Valid ContactInquiryForm form,
                         BindingResult result, Model model) {
        AppUser user = accountOrNull(authentication);
        if (form.getCategory() == ContactCategory.ACCOUNT && user == null) {
            result.rejectValue("category", "login.required", "계정·알림 문의는 로그인 후 접수할 수 있어요.");
        }
        if (result.hasErrors()) {
            model.addAttribute("contactForm", form);
            model.addAttribute("categories", ContactCategory.values());
            model.addAttribute("signedIn", user != null);
            return "contact";
        }
        inquiries.submit(user, form);
        return "redirect:/contact/done";
    }

    @GetMapping("/contact/done") public String done() { return "contact-done"; }

    @GetMapping("/services/request")
    public String serviceReport(Authentication authentication, Model model) {
        ServiceReportForm form = new ServiceReportForm();
        AppUser user = accountOrNull(authentication);
        if (user != null) form.setReplyEmail(user.getEmail());
        model.addAttribute("serviceReportForm", form);
        return "service-report";
    }

    @PostMapping({"/services/request", "/services/report"})
    public String submitServiceReport(Authentication authentication,
                                      @Valid @ModelAttribute("serviceReportForm") ServiceReportForm form,
                                      BindingResult result, RedirectAttributes redirect) {
        if (result.hasErrors()) return "service-report";

        inquiries.submitServiceReport(accountOrNull(authentication), form);
        redirect.addFlashAttribute("reportReceived", true);
        return "redirect:/services/request";
    }

    private AppUser accountOrNull(Authentication authentication) {
        return authentication instanceof OAuth2AuthenticationToken token ? accounts.requireAccount(token) : null;
    }
}
