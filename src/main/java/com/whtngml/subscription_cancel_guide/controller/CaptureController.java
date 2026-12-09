package com.whtngml.subscription_cancel_guide.controller;

import com.whtngml.subscription_cancel_guide.domain.GuideCapture;
import com.whtngml.subscription_cancel_guide.repository.GuideCaptureRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;

/**
 * 공개 안내의 실제 화면 캡처. 승인 때 개인정보를 가리고 만든 이미지만 있다(원본 제보 캡처는 /admin 아래에도 내보내지 않는다).
 * 이미지는 바뀌지 않지만, 놓친 개인정보 때문에 지울 수 있으므로 하루만 캐시한다(지운 뒤 중간 캐시가 오래 보내지 않게).
 */
@RestController
@RequiredArgsConstructor
public class CaptureController {

    private final GuideCaptureRepository captures;

    @GetMapping("/captures/{id:[0-9]+}")
    @Transactional(readOnly = true)
    public ResponseEntity<byte[]> capture(@PathVariable Long id) {
        GuideCapture capture = captures.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        return ResponseEntity.ok()
                .cacheControl(CacheControl.maxAge(Duration.ofDays(1)).cachePublic())
                .contentType(MediaType.parseMediaType(GuideCapture.CONTENT_TYPE))
                .body(capture.getData());
    }
}
