package com.whtngml.subscription_cancel_guide.domain;

import java.util.Set;

// 사용량을 보내는 기기 종류. 기기마다 알아볼 수 있는 식별자 종류가 다르다
public enum DeviceSource {
    ANDROID("안드로이드 앱", Set.of(IdentifierKind.ANDROID_PACKAGE)),
    BROWSER("브라우저 확장", Set.of(IdentifierKind.WEB_DOMAIN)),
    IOS_SHORTCUT("아이폰 단축어", Set.of(IdentifierKind.IOS_APP_NAME)),
    WINDOWS("윈도우 프로그램", Set.of(IdentifierKind.WINDOWS_PROCESS, IdentifierKind.WEB_DOMAIN)),
    MAC("맥 앱", Set.of(IdentifierKind.MAC_BUNDLE_ID, IdentifierKind.WEB_DOMAIN));

    private final String label;
    private final Set<IdentifierKind> kinds;

    DeviceSource(String label, Set<IdentifierKind> kinds) {
        this.label = label;
        this.kinds = kinds;
    }

    public String label() {
        return label;
    }

    public Set<IdentifierKind> kinds() {
        return kinds;
    }
}
