package com.whtngml.subscription_cancel_guide.domain;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
@Getter @RequiredArgsConstructor
public enum PaymentRoute {
 WEBSITE("공식 웹사이트"), APPLE("Apple App Store"), GOOGLE("Google Play"), TOSS("토스"), TELECOM("통신사 결제"), OTHER("기타");
 private final String label;

 public String getGuideLabel() {
     return this == OTHER ? "앱에서 직접 결제·기타" : label;
 }
}
