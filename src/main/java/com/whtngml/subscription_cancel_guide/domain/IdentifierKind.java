package com.whtngml.subscription_cancel_guide.domain;

import java.util.Locale;

// 서비스를 기기에서 알아보는 값의 종류 (앱 패키지, 사이트 주소 등)
public enum IdentifierKind {
    ANDROID_PACKAGE("안드로이드 앱"),
    IOS_APP_NAME("아이폰 앱 이름"),
    WEB_DOMAIN("웹 사이트"),
    WINDOWS_PROCESS("윈도우 프로그램"),
    MAC_BUNDLE_ID("맥 앱");

    private final String label;

    IdentifierKind(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    /** 앞뒤 공백을 지운다. 사이트 주소는 소문자로 바꾸고 http(s)://, www., 끝의 /를 뗀다 */
    public static String normalize(IdentifierKind kind, String value) {
        if (value == null) return "";
        String text = value.strip();
        if (kind == WEB_DOMAIN) {
            text = text.toLowerCase(Locale.ROOT);
            if (text.startsWith("https://")) text = text.substring("https://".length());
            else if (text.startsWith("http://")) text = text.substring("http://".length());
            if (text.startsWith("www.")) text = text.substring("www.".length());
            while (text.endsWith("/")) text = text.substring(0, text.length() - 1);
        }
        return text;
    }
}
