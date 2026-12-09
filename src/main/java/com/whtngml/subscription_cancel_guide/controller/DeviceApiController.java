package com.whtngml.subscription_cancel_guide.controller;

import com.whtngml.subscription_cancel_guide.device.DeviceLinkService;
import com.whtngml.subscription_cancel_guide.device.DevicePairRateLimiter;
import com.whtngml.subscription_cancel_guide.device.DeviceSecrets;
import com.whtngml.subscription_cancel_guide.device.DeviceUsageService;
import com.whtngml.subscription_cancel_guide.domain.DeviceSource;
import com.whtngml.subscription_cancel_guide.domain.DeviceToken;
import com.whtngml.subscription_cancel_guide.repository.DeviceTokenRepository;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 기기(안드로이드 앱, 브라우저 확장 등)가 쓰는 API (설계 2026-12-09-device-usage-server-design.md 4장).
 */
@RestController
@RequestMapping("/api/device")
@RequiredArgsConstructor
public class DeviceApiController {

    private final DeviceLinkService links;
    private final DeviceUsageService usageService;
    private final DevicePairRateLimiter pairLimiter;
    private final DeviceTokenRepository tokens;

    public record PairRequest(String code, DeviceSource source, String deviceName) {
    }

    public record UsageRequest(String token, List<DeviceUsageService.UsageItem> items) {
    }

    static class UnauthorizedDevice extends RuntimeException {
    }

    @PostMapping("/pair")
    public ResponseEntity<Map<String, String>> pair(@RequestBody PairRequest request, HttpServletRequest http) {
        if (!pairLimiter.tryAcquire(http.getRemoteAddr())) {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).body(Map.of("error", "잠시 뒤 다시 시도해 주세요."));
        }
        return links.pair(request.code(), request.source(), request.deviceName())
                .map(token -> ResponseEntity.status(HttpStatus.CREATED).body(Map.of("token", token)))
                .orElseGet(() -> {
                    pairLimiter.recordFailure();
                    return ResponseEntity.badRequest().body(Map.of("error", "연결 코드가 맞지 않거나 시간이 지났어요."));
                });
    }

    @GetMapping("/identifiers")
    public List<DeviceUsageService.IdentifierView> identifiers(@RequestHeader(value = "Authorization", required = false) String authorization) {
        return usageService.identifiers(device(authorization, null));
    }

    @PostMapping("/usage")
    public DeviceUsageService.UsageResult usage(@RequestHeader(value = "Authorization", required = false) String authorization,
                                                @RequestBody UsageRequest request) {
        return usageService.save(device(authorization, request.token()), request.items());
    }

    @DeleteMapping
    public ResponseEntity<Void> unpair(@RequestHeader(value = "Authorization", required = false) String authorization) {
        links.revokeToken(device(authorization, null));
        return ResponseEntity.noContent().build();
    }

    @ExceptionHandler(UnauthorizedDevice.class)
    public ResponseEntity<Map<String, String>> unauthorized() {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "기기 연결이 필요해요."));
    }

    // 헤더의 Bearer 토큰, 없으면 본문 token(아이폰 단축어). 해제된 토큰은 찾지 않는다
    private DeviceToken device(String authorization, String bodyToken) {
        String raw = null;
        if (authorization != null && authorization.startsWith("Bearer ")) raw = authorization.substring("Bearer ".length()).strip();
        else if (bodyToken != null) raw = bodyToken.strip();
        if (raw == null || raw.isEmpty()) throw new UnauthorizedDevice();
        return tokens.findByTokenHashAndRevokedAtIsNull(DeviceSecrets.hash(raw)).orElseThrow(UnauthorizedDevice::new);
    }
}
