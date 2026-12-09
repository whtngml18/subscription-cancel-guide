package com.whtngml.subscription_cancel_guide.domain;

import jakarta.persistence.Basic;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Lob;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(uniqueConstraints = @UniqueConstraint(columnNames = {"submission_id", "image_order"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SubmissionScreenshot {
    public static final String CONTENT_TYPE = "image/jpeg";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "submission_id", nullable = false)
    private Submission submission;

    @Column(name = "image_order", nullable = false)
    private int imageOrder;

    @Lob
    @Basic(fetch = FetchType.LAZY)
    @Column(nullable = false, length = 5_242_880)
    private byte[] data;

    @Column(nullable = false, length = 20)
    private String contentType;

    // 개인정보 자동 가리기 상태. 기존 캡처는 비어 있을 수 있고, 비어 있으면 PENDING으로 본다
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(length = 20)
    private MaskStatus maskStatus;

    @ColumnDefault("0")
    @Column(nullable = false)
    private int maskAttempts;

    // 가릴 네모 목록 JSON (MaskBoxesJson). 원본 data는 그대로 두고 볼 때마다 칠한다
    @Column(columnDefinition = "TEXT")
    private String masksJson;

    // 두 탭이나 뒤에서 처리하는 작업이 동시에 네모 목록을 고칠 때, 늦게 끝난 쪽이 예전 목록으로 덮어써
    // 관리자 네모를 지우지 않게 한다 (판이 다르면 저장을 거절). 기존 행은 0으로 채워진다
    @Version
    @ColumnDefault("0")
    @Column(nullable = false)
    private long version;

    public SubmissionScreenshot(Submission submission, int imageOrder, byte[] data) {
        this.submission = submission;
        this.imageOrder = imageOrder;
        this.data = data;
        this.contentType = CONTENT_TYPE;
        this.maskStatus = MaskStatus.PENDING;
    }

    public MaskStatus effectiveMaskStatus() {
        return maskStatus == null ? MaskStatus.PENDING : maskStatus;
    }

    public void markMasked(String json) {
        this.masksJson = json;
        this.maskStatus = MaskStatus.DONE;
        this.maskAttempts = 0;
    }

    /** 자동 가리기 실패를 센다. maxAttempts번 실패하면 FAILED */
    public void recordMaskFailure(int maxAttempts) {
        this.maskAttempts++;
        this.maskStatus = maskAttempts >= maxAttempts ? MaskStatus.FAILED : MaskStatus.PENDING;
    }

    public void updateMasks(String json) {
        this.masksJson = json;
    }

    /** 처음부터 다시 가린다. keptJson에는 남길 네모(관리자 네모)만 들어 있다 */
    public void resetMask(String keptJson) {
        this.masksJson = keptJson;
        this.maskStatus = MaskStatus.PENDING;
        this.maskAttempts = 0;
    }
}
