package com.whtngml.subscription_cancel_guide.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.ui.Model;
import org.springframework.core.env.Environment;
import com.whtngml.subscription_cancel_guide.service.ContactInquiryService;
import com.whtngml.subscription_cancel_guide.service.SubmissionService;

@Controller
@RequestMapping("/admin")
public class AdminController {
    private final ContactInquiryService contacts;
    private final SubmissionService submissions;
    private final Environment environment;

    public AdminController(ContactInquiryService contacts, SubmissionService submissions, Environment environment) {
        this.contacts = contacts;
        this.submissions = submissions;
        this.environment = environment;
    }

    @GetMapping
    public String dashboard(Model model) {
        model.addAttribute("openContactCount", contacts.openCount());
        model.addAttribute("pendingSubmissionCount", submissions.countPending());
        return "admin/dashboard";
    }

    @GetMapping("/login")
    public String login() {
        return "admin/login";
    }

    @org.springframework.web.bind.annotation.ModelAttribute("localTestEnabled")
    public boolean localTestEnabled() {
        return environment.matchesProfiles("local-test");
    }
}
