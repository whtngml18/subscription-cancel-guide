package com.whtngml.subscription_cancel_guide.domain;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum GuideDevice {
    DESKTOP("PC 웹"),
    ANDROID("안드로이드"),
    IOS("아이폰·아이패드"),
    ANY("기기 공통·잘 모르겠어요");

    private final String label;

    public String getPublicLabel() {
        return this == ANY ? "기기 공통" : label;
    }
}

