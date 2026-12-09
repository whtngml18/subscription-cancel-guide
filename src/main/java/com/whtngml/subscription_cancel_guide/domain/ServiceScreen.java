package com.whtngml.subscription_cancel_guide.domain;

import com.whtngml.subscription_cancel_guide.dto.ScreenSpec;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDate;

/**
 * 서비스 화면 모음의 화면 하나 (설계 2026-12-09-service-screen-collection-design.md).
 * 관리자가 확인한 단계 그림을 서비스별로 모아 두고 다른 단계·제보에서 다시 쓴다.
 * 서비스 + 기기 틀 + 화면 이름(명세의 위쪽 막대 제목)이 같으면 같은 화면이다.
 */
@Entity
@Table(name = "service_screen", uniqueConstraints = @UniqueConstraint(columnNames = {"subscription_id", "frame", "name"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ServiceScreen {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "subscription_id", nullable = false)
    private Subscription subscription;

    // MySQL에서 enum 칸이 되지 않게 문자 칸으로 둔다 (기기 틀이 늘어도 칸을 바꾸지 않게)
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private ScreenSpec.Frame frame;

    @Column(nullable = false, length = 50)
    private String name;

    @Column(nullable = false, length = 4000)
    private String specJson;

    @Column(nullable = false)
    private LocalDate savedAt;

    public ServiceScreen(Subscription subscription, ScreenSpec spec, LocalDate savedAt) {
        this.subscription = subscription;
        this.frame = spec.frame();
        this.name = spec.header().title();
        this.specJson = spec.write();
        this.savedAt = savedAt;
    }

    public void replace(ScreenSpec spec, LocalDate savedAt) {
        this.specJson = spec.write();
        this.savedAt = savedAt;
    }

    /** 저장된 명세. 검사에 걸리면 null (목록·불러오기·맞추기에서 건너뛴다) */
    public ScreenSpec getSpec() {
        return ScreenSpec.readOrNull(specJson);
    }
}
