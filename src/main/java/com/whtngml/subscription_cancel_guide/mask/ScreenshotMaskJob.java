package com.whtngml.subscription_cancel_guide.mask;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

// 1분마다(앞 실행이 끝난 뒤) 아직 가리지 않은 캡처를 최대 3장씩 처리한다. 제보자는 기다리지 않는다
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.screenshot-mask.job-enabled", havingValue = "true", matchIfMissing = true)
class ScreenshotMaskJob {
    private static final int BATCH = 3;

    private final ScreenshotMasker masker;

    @Scheduled(fixedDelay = 60_000, initialDelay = 60_000)
    void run() {
        for (Long id : masker.pendingIds(BATCH)) {
            try {
                masker.processOne(id);
            } catch (RuntimeException e) {
                log.warn("캡처 {} 가리기 처리 중 오류 ({})", id, e.getClass().getSimpleName());
            }
        }
    }
}
