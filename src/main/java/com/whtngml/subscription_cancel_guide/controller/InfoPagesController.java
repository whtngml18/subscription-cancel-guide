package com.whtngml.subscription_cancel_guide.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class InfoPagesController {
    @GetMapping("/about")
    public String about() { return "about"; }

    @GetMapping("/faq")
    public String faq() { return "faq"; }

}
