package com.whtngml.subscription_cancel_guide.ai;

// 캡처의 개인정보 위치를 AI에게서 받지 못했을 때 (키 없음, 연결 실패, 형식 오류)
public class PrivacyBoxException extends RuntimeException {
    public PrivacyBoxException(String message) {
        super(message);
    }

    public PrivacyBoxException(String message, Throwable cause) {
        super(message, cause);
    }
}
