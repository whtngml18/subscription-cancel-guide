package com.whtngml.subscription_cancel_guide.domain;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;

// 연결된 기기 하나(안드로이드 앱, 브라우저 확장 등). 토큰 원문은 기기만 갖고 서버에는 해시만 있다
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class DeviceToken {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "owner_id", nullable = false)
    private AppUser owner;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private DeviceSource source;

    @Column(nullable = false, unique = true, length = 64)
    private String tokenHash;

    @Column(nullable = false, length = 50)
    private String deviceName;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    private LocalDateTime lastSeenAt;

    private LocalDateTime revokedAt;

    public DeviceToken(AppUser owner, DeviceSource source, String tokenHash, String deviceName) {
        this.owner = owner;
        this.source = source;
        this.tokenHash = tokenHash;
        this.deviceName = deviceName;
        this.createdAt = LocalDateTime.now();
    }

    public void seen() {
        this.lastSeenAt = LocalDateTime.now();
    }

    public void revoke() {
        if (revokedAt == null) this.revokedAt = LocalDateTime.now();
    }

    public boolean active() {
        return revokedAt == null;
    }
}
