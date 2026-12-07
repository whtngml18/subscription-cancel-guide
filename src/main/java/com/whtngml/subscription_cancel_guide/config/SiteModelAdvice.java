package com.whtngml.subscription_cancel_guide.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

// 모든 화면에서 ${baseUrl}(사이트 주소)와 ${signedIn}(사용자 로그인 여부)을 쓸 수 있게 한다
@ControllerAdvice
public class SiteModelAdvice {

    private final String baseUrl;

    public SiteModelAdvice(@Value("${app.base-url}") String baseUrl) {
        this.baseUrl = baseUrl;
    }

    @ModelAttribute("baseUrl")
    public String baseUrl() {
        return baseUrl;
    }

    // 상단 메뉴에서 "로그인" 대신 "내 정보"를 보여 줄지 정한다. 관리자 로그인은 사용자 로그인으로 보지 않는다
    @ModelAttribute("signedIn")
    public boolean signedIn(Authentication authentication) {
        return authentication instanceof OAuth2AuthenticationToken && authentication.isAuthenticated();
    }
}
