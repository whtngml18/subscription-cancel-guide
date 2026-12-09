package com.whtngml.subscription_cancel_guide.device;

import com.whtngml.subscription_cancel_guide.domain.AppUser;
import com.whtngml.subscription_cancel_guide.domain.DeviceLinkCode;
import com.whtngml.subscription_cancel_guide.domain.DeviceSource;
import com.whtngml.subscription_cancel_guide.domain.DeviceToken;
import com.whtngml.subscription_cancel_guide.repository.DailyUsageRepository;
import com.whtngml.subscription_cancel_guide.repository.DeviceLinkCodeRepository;
import com.whtngml.subscription_cancel_guide.repository.DeviceTokenRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * 기기 연결: 웹에서 받은 6자리 코드를 기기가 입력하면 기기 전용 토큰을 준다.
 * 코드·토큰은 해시만 저장한다. 틀린 코드는 누구의 코드인지 알 수 없으므로, 8자리 코드(약 6,500억 가지)와
 * IP당·전체 실패 횟수 제한(DevicePairRateLimiter)으로 맞혀 보는 것을 막는다.
 */
@Service
@RequiredArgsConstructor
public class DeviceLinkService {
    static final Duration CODE_LIFETIME = Duration.ofMinutes(10);
    static final int MAX_DEVICE_NAME = 50;

    private final DeviceLinkCodeRepository codes;
    private final DeviceTokenRepository tokens;
    private final DailyUsageRepository usages;

    public record IssuedCode(String code, LocalDateTime expiresAt) {
    }

    /** 새 코드를 만든다. 이 사용자의 이전 코드는 지운다 */
    @Transactional
    public IssuedCode issueCode(AppUser owner) {
        codes.deleteAllByOwner(owner);
        codes.flush();
        LocalDateTime now = LocalDateTime.now();
        String code;
        do {
            code = DeviceSecrets.newCode();
        } while (codes.findAllByCodeHash(DeviceSecrets.hash(code)).stream().anyMatch(existing -> existing.usable(now)));
        LocalDateTime expiresAt = now.plus(CODE_LIFETIME);
        codes.save(new DeviceLinkCode(owner, DeviceSecrets.hash(code), expiresAt));
        return new IssuedCode(code, expiresAt);
    }

    /** 맞는 코드면 토큰 원문(기기에만 한 번 보여 줌), 아니면 빈 값. 쓴 코드는 지운다 */
    @Transactional
    public Optional<String> pair(String code, DeviceSource source, String deviceName) {
        String normalized = DeviceSecrets.normalizeCode(code);
        if (source == null || !DeviceSecrets.wellFormedCode(normalized)) return Optional.empty();
        LocalDateTime now = LocalDateTime.now();
        List<DeviceLinkCode> matches = codes.findAllByCodeHash(DeviceSecrets.hash(normalized)).stream()
                .filter(found -> found.usable(now)).toList();
        if (matches.size() != 1) return Optional.empty();
        DeviceLinkCode link = matches.getFirst();
        String token = DeviceSecrets.newToken();
        tokens.save(new DeviceToken(link.getOwner(), source, DeviceSecrets.hash(token), deviceName(deviceName, source)));
        codes.delete(link);
        return Optional.of(token);
    }

    private static String deviceName(String raw, DeviceSource source) {
        String name = raw == null ? "" : raw.strip();
        if (name.isEmpty()) return source.label();
        return name.length() > MAX_DEVICE_NAME ? name.substring(0, MAX_DEVICE_NAME) : name;
    }

    @Transactional(readOnly = true)
    public List<DeviceToken> devices(AppUser owner) {
        return tokens.findAllByOwnerOrderByCreatedAtDesc(owner);
    }

    /** 웹에서 해제. 남의 기기면 404. deleteUsage면 그 기기 출처의 사용 기록도 지운다 */
    @Transactional
    public void revoke(AppUser owner, Long tokenId, boolean deleteUsage) {
        DeviceToken token = tokens.findById(tokenId)
                .filter(found -> found.getOwner().getId().equals(owner.getId()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        token.revoke();
        if (deleteUsage) usages.deleteForOwnerAndSource(owner, token.getSource());
    }

    /** 기기에서 해제 */
    @Transactional
    public void revokeToken(DeviceToken token) {
        tokens.findById(token.getId()).ifPresent(DeviceToken::revoke);
    }
}
