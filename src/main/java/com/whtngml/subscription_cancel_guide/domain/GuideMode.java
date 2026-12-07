package com.whtngml.subscription_cancel_guide.domain;
public enum GuideMode {
    CANCEL("해지 방법"),
    REFUND("환불 방법");

    private final String label;

    GuideMode(String label) { this.label = label; }

    public String getLabel() { return label; }
}
