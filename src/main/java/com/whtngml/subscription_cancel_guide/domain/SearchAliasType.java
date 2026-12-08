package com.whtngml.subscription_cancel_guide.domain;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum SearchAliasType {
    SERVICE_NAME("다른 이름"),   // 영어 이름·앱 이름·예전 이름
    COMPANY("운영사"),           // 운영 회사 이름. 검색할 때 (주)·주식회사 같은 표기는 무시한다
    MERCHANT("가맹점명"),
    PAYMENT_PROVIDER("결제대행사명"),
    DOMAIN("사이트 주소");

    private final String label;
}

