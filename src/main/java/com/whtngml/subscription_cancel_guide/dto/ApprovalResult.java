package com.whtngml.subscription_cancel_guide.dto;

// 제보 승인 결과: 연결한 서비스, 다시 확인이 필요해서 빼고 승인한 "캡처로 보여 주기" 수
public record ApprovalResult(Long subscriptionId, int skippedCaptures) {
}
