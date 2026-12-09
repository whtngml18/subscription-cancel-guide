package com.whtngml.subscription_cancel_guide.domain;

// 가릴 네모를 누가 찾았는지
public enum MaskSource {
    OCR("OCR"),
    AI("AI"),
    ADMIN("관리자");

    private final String label;

    MaskSource(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
