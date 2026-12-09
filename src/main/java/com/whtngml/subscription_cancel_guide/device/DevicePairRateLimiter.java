package com.whtngml.subscription_cancel_guide.device;

import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;

/**
 * 기기 연결(코드 입력) 시도 제한.
 * - IP 하나당 1시간에 10번 (IPv6는 앞 64비트가 같으면 같은 IP로 본다)
 * - IP와 상관없이 10분 동안 틀린 연결이 200번을 넘으면 모두 잠시 막는다 (IP를 바꿔 가며 맞히는 것 대비)
 * 기록은 1분에 한 번만 정리하고, IP 기록이 너무 많으면 새 IP는 막는다(메모리 보호).
 */
@Component
public class DevicePairRateLimiter {
    static final int LIMIT = 10;
    static final Duration WINDOW = Duration.ofHours(1);
    static final int GLOBAL_FAILURES = 200;
    static final Duration GLOBAL_WINDOW = Duration.ofMinutes(10);
    static final int MAX_KEYS = 100_000;
    static final Duration PRUNE_EVERY = Duration.ofMinutes(1);

    private final Map<String, Deque<Instant>> history = new HashMap<>();
    private final Deque<Instant> failures = new ArrayDeque<>();
    private final Clock clock;
    private Instant lastPrune = Instant.EPOCH;

    public DevicePairRateLimiter() {
        this(Clock.systemUTC());
    }

    DevicePairRateLimiter(Clock clock) {
        this.clock = clock;
    }

    public synchronized boolean tryAcquire(String address) {
        Instant now = clock.instant();
        while (!failures.isEmpty() && failures.peekFirst().isBefore(now.minus(GLOBAL_WINDOW))) failures.pollFirst();
        if (failures.size() >= GLOBAL_FAILURES) return false;
        if (lastPrune.plus(PRUNE_EVERY).isBefore(now)) {
            Instant from = now.minus(WINDOW);
            history.values().forEach(times -> {
                while (!times.isEmpty() && times.peekFirst().isBefore(from)) times.pollFirst();
            });
            history.values().removeIf(Deque::isEmpty);
            lastPrune = now;
        }
        String key = key(address);
        Deque<Instant> times = history.get(key);
        if (times == null) {
            if (history.size() >= MAX_KEYS) return false;
            times = new ArrayDeque<>();
            history.put(key, times);
        }
        while (!times.isEmpty() && times.peekFirst().isBefore(now.minus(WINDOW))) times.pollFirst();
        if (times.size() >= LIMIT) return false;
        times.addLast(now);
        return true;
    }

    /** 틀린 코드로 연결을 시도했을 때 (전체 실패 한도에 센다) */
    public synchronized void recordFailure() {
        failures.addLast(clock.instant());
    }

    // IPv6는 앞 네 묶음(64비트)만 쓴다
    static String key(String address) {
        if (address == null) return "";
        if (!address.contains(":")) return address;
        String[] groups = address.split(":", -1);
        StringBuilder prefix = new StringBuilder();
        for (int i = 0; i < Math.min(4, groups.length); i++) {
            if (i > 0) prefix.append(':');
            prefix.append(groups[i]);
        }
        return prefix.toString();
    }
}
