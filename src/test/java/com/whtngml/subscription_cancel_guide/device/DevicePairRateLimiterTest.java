package com.whtngml.subscription_cancel_guide.device;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

class DevicePairRateLimiterTest {

    static final class MovableClock extends Clock {
        Instant now = Instant.parse("2026-12-10T00:00:00Z");

        @Override public ZoneOffset getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(java.time.ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    }

    @Test
    void tenPerIpPerHour() {
        MovableClock clock = new MovableClock();
        DevicePairRateLimiter limiter = new DevicePairRateLimiter(clock);
        for (int i = 0; i < 10; i++) assertThat(limiter.tryAcquire("1.2.3.4")).isTrue();
        assertThat(limiter.tryAcquire("1.2.3.4")).isFalse();
        assertThat(limiter.tryAcquire("5.6.7.8")).isTrue();
        clock.now = clock.now.plus(Duration.ofMinutes(61));
        assertThat(limiter.tryAcquire("1.2.3.4")).isTrue();
    }

    // IP를 바꿔 가며 맞히는 것을 막는다: IP와 상관없이 10분 동안 틀린 연결이 200번을 넘으면 모두 잠시 막는다
    @Test
    void globalFailureBudgetBlocksEveryIp() {
        MovableClock clock = new MovableClock();
        DevicePairRateLimiter limiter = new DevicePairRateLimiter(clock);
        for (int i = 0; i < 200; i++) limiter.recordFailure();
        assertThat(limiter.tryAcquire("9.9.9.9")).isFalse();
        clock.now = clock.now.plus(Duration.ofMinutes(11));
        assertThat(limiter.tryAcquire("9.9.9.9")).isTrue();
    }

    // IPv6는 한 사람이 /64 묶음 안의 주소를 마음대로 바꿀 수 있어 앞 64비트를 같은 IP로 본다
    @Test
    void ipv6SharesSlash64() {
        DevicePairRateLimiter limiter = new DevicePairRateLimiter(new MovableClock());
        for (int i = 0; i < 10; i++) assertThat(limiter.tryAcquire("2001:db8:1:2:0:0:0:" + Integer.toHexString(i + 1))).isTrue();
        assertThat(limiter.tryAcquire("2001:db8:1:2:ffff:0:0:99")).isFalse();
        assertThat(limiter.tryAcquire("2001:db8:1:3:0:0:0:1")).isTrue();
    }
}
