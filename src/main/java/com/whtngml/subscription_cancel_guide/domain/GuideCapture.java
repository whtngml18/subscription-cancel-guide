package com.whtngml.subscription_cancel_guide.domain;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 안내 단계에 보여 줄 실제 화면 캡처 이미지. 승인할 때 제보 캡처의 개인정보를 가리고 누를 곳을 그려 새로 만든다.
 * 원본 제보 캡처와 달리 승인·반려 때 지우지 않고, 단계에서 빠지면 지운다. 바꾸지 않으므로 /captures/{id}를 오래 캐시해도 된다.
 */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class GuideCapture {
    public static final String CONTENT_TYPE = "image/jpeg";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Lob
    @Basic(fetch = FetchType.LAZY)
    @Column(nullable = false, length = 5_242_880)
    private byte[] data;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    public GuideCapture(byte[] data) {
        this.data = data;
        this.createdAt = LocalDateTime.now();
    }
}
