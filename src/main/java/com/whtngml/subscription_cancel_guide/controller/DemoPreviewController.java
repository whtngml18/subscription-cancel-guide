package com.whtngml.subscription_cancel_guide.controller;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class DemoPreviewController {
    private final boolean previewEnabled;

    public DemoPreviewController(@Value("${app.preview.enabled:false}") boolean previewEnabled) {
        this.previewEnabled = previewEnabled;
    }

    @GetMapping("/demo")
    public Object demo() {
        return previewEnabled ? "feature-demo" : ResponseEntity.notFound().build();
    }
}
