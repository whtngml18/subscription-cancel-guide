package com.whtngml.subscription_cancel_guide.domain;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter @RequiredArgsConstructor
public enum ContactStatus {
    RECEIVED("접수됨"), REVIEWING("검토 중"), COMPLETED("처리 완료"), ON_HOLD("보류");
    private final String label;
}
