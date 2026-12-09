package com.whtngml.subscription_cancel_guide.mask;

// "개인정보 아님 확인 요청" 결과: 뺐음 / 개인정보로 보여 그대로 둠 / OCR이 없어 확인할 수 없음
public enum VerifyResult {
    REMOVED, KEPT, OCR_UNAVAILABLE
}
