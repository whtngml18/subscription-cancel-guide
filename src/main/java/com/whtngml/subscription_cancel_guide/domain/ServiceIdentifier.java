package com.whtngml.subscription_cancel_guide.domain;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * 서비스를 기기에서 알아보는 값. 예: 넷플릭스 ↔ com.netflix.mediaclient(안드로이드 앱), netflix.com(웹 사이트).
 * 관리자가 입력하고, 기기는 사용자가 등록한 구독의 값만 받아 사용량을 잰다. (종류, 값)은 서비스 전체에서 하나뿐이다.
 */
@Entity
@Table(uniqueConstraints = @UniqueConstraint(columnNames = {"kind", "identifier_value"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ServiceIdentifier {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "subscription_id", nullable = false)
    private Subscription subscription;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private IdentifierKind kind;

    @Column(name = "identifier_value", nullable = false, length = 200)
    private String value;

    public ServiceIdentifier(Subscription subscription, IdentifierKind kind, String value) {
        this.subscription = subscription;
        this.kind = kind;
        this.value = value;
    }
}
