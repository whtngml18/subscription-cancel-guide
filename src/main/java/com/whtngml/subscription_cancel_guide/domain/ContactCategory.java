package com.whtngml.subscription_cancel_guide.domain;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter @RequiredArgsConstructor
public enum ContactCategory {
    ACCOUNT("계정·알림"), SITE("사이트 이용"), OTHER("기타");
    private final String label;
}
