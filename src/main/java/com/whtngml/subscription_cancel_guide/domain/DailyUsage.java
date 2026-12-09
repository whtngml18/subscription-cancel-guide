package com.whtngml.subscription_cancel_guide.domain;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDate;
import java.time.LocalDateTime;

// 내 구독 하나의 하루 사용량(기기 출처별). 같은 날 같은 출처 값은 덮어쓴다. 분이나 횟수는 출처에 따라 없을 수 있다
@Entity
@Table(uniqueConstraints = @UniqueConstraint(columnNames = {"user_subscription_id", "usage_date", "source"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class DailyUsage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_subscription_id", nullable = false)
    private UserSubscription userSubscription;

    @Column(name = "usage_date", nullable = false)
    private LocalDate date;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private DeviceSource source;

    private Integer usedMinutes;

    private Integer launches;

    @Column(nullable = false)
    private LocalDateTime updatedAt;

    public DailyUsage(UserSubscription userSubscription, LocalDate date, DeviceSource source) {
        this.userSubscription = userSubscription;
        this.date = date;
        this.source = source;
        this.updatedAt = LocalDateTime.now();
    }

    public void overwrite(Integer usedMinutes, Integer launches) {
        this.usedMinutes = usedMinutes;
        this.launches = launches;
        this.updatedAt = LocalDateTime.now();
    }

    public boolean used() {
        return (usedMinutes != null && usedMinutes > 0) || (launches != null && launches > 0);
    }
}
