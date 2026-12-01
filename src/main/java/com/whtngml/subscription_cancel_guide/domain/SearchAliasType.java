package com.whtngml.subscription_cancel_guide.domain;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum SearchAliasType {
    SERVICE_NAME("서비스 이름"),
    MERCHANT("가맹점명"),
    PAYMENT_PROVIDER("결제대행사명"),
    DOMAIN("사이트 주소");

    private final String label;
}

