package com.whtngml.subscription_cancel_guide.domain;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PaymentGuide {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Subscription subscription;

    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 20)
    private PaymentRoute route;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 10)
    private GuideMode mode;
    @Enumerated(EnumType.STRING) @Column(length = 12)
    private GuideDevice device;

    @Column(nullable = false, length = 100)
    private String title;
    @Column(nullable = false, length = 4000)
    private String instructions;
    // 단계마다 그림 명세가 붙어 길어질 수 있어 큰 글 칸(MEDIUMTEXT)에 둔다 (운영 칸 변경은 data-mysql.sql)
    @Column(columnDefinition = "MEDIUMTEXT")
    private String illustrationJson;
    @Column(length = 1500)
    private String caution;
    @Column(length = 500)
    private String officialUrl;
    @Column(nullable = false)
    private LocalDate verifiedAt;

    public PaymentGuide(Subscription subscription) {
        this.subscription = subscription;
    }

    // 기기 정보가 없던 예전 안내도 공통 안내로 유지한다.
    public GuideDevice getDevice() {
        return device == null ? GuideDevice.ANY : device;
    }

    public List<String> getInstructionLines() {
        return instructions == null ? List.of()
                : Arrays.stream(instructions.split("\\R")).map(String::strip).filter(line -> !line.isEmpty()).toList();
    }

    public void update(PaymentRoute route, GuideMode mode, GuideDevice device, String title,
                       String instructions, String caution, String officialUrl, LocalDate verifiedAt) {
        if (this.route != route || this.mode != mode || getDevice() != device
                || !Objects.equals(this.instructions, instructions)) {
            this.illustrationJson = null;
        }
        this.route = route;
        this.mode = mode;
        this.device = device;
        this.title = title;
        this.instructions = instructions;
        this.caution = caution;
        this.officialUrl = officialUrl;
        this.verifiedAt = verifiedAt;
    }

    public void attachIllustrations(String json) {
        this.illustrationJson = json;
    }
}
