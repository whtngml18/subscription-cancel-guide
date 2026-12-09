package com.whtngml.subscription_cancel_guide.domain;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.Set;

// 사용자가 글로 보낸 해지 방법 제보. 관리자가 승인해야 가이드로 공개된다.
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Submission {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 50)
    private String serviceName;

    @Column(nullable = false, length = 1000)
    private String rawText;

    // 예전 제보에는 결제 경로와 기기 정보가 없을 수 있다.
    @Enumerated(EnumType.STRING)
    @Column(length = 10)
    private GuideMode guideMode;
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private PaymentRoute paymentRoute;
    @Enumerated(EnumType.STRING)
    @Column(length = 12)
    private GuideDevice guideDevice;
    @Column(length = 500)
    private String officialGuideUrl;

    // AI가 나눈 단계 JSON (AI를 안 썼거나 실패했으면 null)
    // 단계마다 그림 명세가 붙어 길어질 수 있어 큰 글 칸(MEDIUMTEXT)에 둔다 (운영 칸 변경은 data-mysql.sql)
    @Column(columnDefinition = "MEDIUMTEXT")
    private String aiStepsJson;

    // 사용자가 더 알려 준 정보 (모두 선택)
    @Convert(converter = ChannelSetConverter.class)
    @Column(length = 40)
    private Set<CancelChannel> channels = EnumSet.noneOf(CancelChannel.class);

    @Column(length = 500)
    private String caution;

    // 승인 전에는 공개 주소(/icons/{id})로 보이지 않는다
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "icon_id")
    private IconImage icon;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SubmissionStatus status;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    // 승인하면 연결되는 서비스 (검토 대기·반려일 때는 null)
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "subscription_id")
    private Subscription subscription;

    public Submission(String serviceName, String rawText, String aiStepsJson,
                      Set<CancelChannel> channels, String caution, IconImage icon) {
        this.serviceName = serviceName;
        this.rawText = rawText;
        this.aiStepsJson = aiStepsJson;
        this.channels = channels == null || channels.isEmpty()
                ? EnumSet.noneOf(CancelChannel.class) : EnumSet.copyOf(channels);
        this.caution = caution;
        this.icon = icon;
        this.status = SubmissionStatus.PENDING;
        this.createdAt = LocalDateTime.now();
    }

    public void recordGuideContext(GuideMode mode, PaymentRoute route, GuideDevice device, String officialUrl) {
        this.guideMode = mode;
        this.paymentRoute = route;
        this.guideDevice = device;
        this.officialGuideUrl = officialUrl == null || officialUrl.isBlank() ? null : officialUrl.strip();
    }

    /** 관리자 검토 화면에서 AI로 만든 단계(그림)를 저장한다. 다시 만들면 덮어쓴다 */
    public void updateAiSteps(String aiStepsJson) {
        this.aiStepsJson = aiStepsJson;
    }

    public boolean hasGuideContext() {
        return guideMode != null && paymentRoute != null && guideDevice != null;
    }

    // 해지하는 곳이나 주의할 점을 알려 줬는지 (승인 화면의 "가져오기" 체크박스 표시 여부)
    public boolean hasDetails() {
        return !channels.isEmpty() || (caution != null && !caution.isBlank());
    }

    public boolean isPending() {
        return status == SubmissionStatus.PENDING;
    }

    public void approve(Subscription subscription) {
        checkPending();
        this.status = SubmissionStatus.APPROVED;
        this.subscription = subscription;
    }

    public void reject() {
        checkPending();
        this.status = SubmissionStatus.REJECTED;
    }

    // 서비스가 삭제될 때 제보는 남기고 연결만 끊는다
    public void unlink() {
        this.subscription = null;
    }

    private void checkPending() {
        if (!isPending()) {
            throw new IllegalStateException("이미 처리한 제보예요.");
        }
    }
}
