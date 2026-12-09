package com.whtngml.subscription_cancel_guide.device;

import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;

// 기기 연결(코드 입력) 시도를 IP 하나당 1시간에 10번까지만 허용한다. 6자리 코드를 차례로 넣어 보는 것을 막는다
@Component
public class DevicePairRateLimiter {
    static final int LIMIT = 10;
    static final Duration WINDOW = Duration.ofHours(1);

    private final Map<String, Deque<Instant>> history = new HashMap<>();
    private final Clock clock;

    public DevicePairRateLimiter() {
        this(Clock.systemUTC());
    }

    DevicePairRateLimiter(Clock clock) {
        this.clock = clock;
    }

    public synchronized boolean tryAcquire(String key) {
        Instant now = clock.instant();
        Instant from = now.minus(WINDOW);
        history.values().forEach(times -> {
            while (!times.isEmpty() && times.peekFirst().isBefore(from)) times.pollFirst();
        });
        history.values().removeIf(Deque::isEmpty);
        Deque<Instant> times = history.computeIfAbsent(key, ignored -> new ArrayDeque<>());
        if (times.size() >= LIMIT) return false;
        times.addLast(now);
        return true;
    }
}
