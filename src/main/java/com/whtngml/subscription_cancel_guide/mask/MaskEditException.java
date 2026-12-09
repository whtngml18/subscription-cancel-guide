package com.whtngml.subscription_cancel_guide.mask;

// 관리자가 그린 네모가 검사를 통과하지 못했을 때. 메시지를 그대로 화면에 보여 준다
public class MaskEditException extends RuntimeException {
    public MaskEditException(String message) {
        super(message);
    }
}
