package com.whtngml.subscription_cancel_guide.service;

// "캡처로 보여 주기" 계획이 검사를 통과하지 못했을 때. 메시지를 그대로 화면에 보여 준다
public class StepCaptureException extends RuntimeException {
    public StepCaptureException(String message) {
        super(message);
    }
}
