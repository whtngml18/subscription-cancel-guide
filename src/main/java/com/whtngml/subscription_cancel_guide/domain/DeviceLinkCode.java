package com.whtngml.subscription_cancel_guide.domain;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

// 기기 연결 코드 (6자리, 10분). 원문은 화면에 한 번만 보여 주고 해시만 저장한다. 사용자당 하나
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class DeviceLinkCode {
    public static final int MAX_ATTEMPTS = 5;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "owner_id", nullable = false)
    private AppUser owner;

    @Column(nullable = false, length = 64)
    private String codeHash;

    @Column(nullable = false)
    private LocalDateTime expiresAt;

    @Column(nullable = false)
    private int attempts;

    public DeviceLinkCode(AppUser owner, String codeHash, LocalDateTime expiresAt) {
        this.owner = owner;
        this.codeHash = codeHash;
        this.expiresAt = expiresAt;
    }

    public void recordFailure() {
        attempts++;
    }

    public boolean usable(LocalDateTime now) {
        return attempts < MAX_ATTEMPTS && now.isBefore(expiresAt);
    }
}
