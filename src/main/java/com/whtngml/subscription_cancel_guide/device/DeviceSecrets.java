package com.whtngml.subscription_cancel_guide.device;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

/**
 * 기기 연결 코드와 기기 토큰. 원문은 사용자·기기에게 한 번만 보여 주고, 서버에는 SHA-256 해시만 저장한다.
 */
public final class DeviceSecrets {
    private static final SecureRandom RANDOM = new SecureRandom();

    private DeviceSecrets() {
    }

    /** 6자리 숫자 연결 코드 */
    public static String newCode() {
        return String.format("%06d", RANDOM.nextInt(1_000_000));
    }

    /** 32바이트 무작위 기기 토큰 (base64url, 패딩 없음) */
    public static String newToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public static String hash(String raw) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** 원문의 해시가 저장된 해시와 같은지 (비교 시간이 값에 따라 달라지지 않게 MessageDigest.isEqual) */
    public static boolean matches(String raw, String storedHash) {
        if (raw == null || storedHash == null) return false;
        return MessageDigest.isEqual(hash(raw).getBytes(StandardCharsets.US_ASCII), storedHash.getBytes(StandardCharsets.US_ASCII));
    }
}
