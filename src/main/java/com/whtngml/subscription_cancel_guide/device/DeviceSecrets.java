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

    // 헷갈리는 0·O·1·I·L·U를 뺀 30글자. 8자리면 약 6,500억 가지라 여러 IP로 맞혀 보는 것도 사실상 불가능하다
    static final String CODE_ALPHABET = "23456789ABCDEFGHJKMNPQRSTVWXYZ";
    public static final int CODE_LENGTH = 8;

    /** 8자리 연결 코드 (대문자·숫자) */
    public static String newCode() {
        StringBuilder code = new StringBuilder(CODE_LENGTH);
        for (int i = 0; i < CODE_LENGTH; i++) code.append(CODE_ALPHABET.charAt(RANDOM.nextInt(CODE_ALPHABET.length())));
        return code.toString();
    }

    /** 입력한 코드를 비교할 모양으로: 대문자로 바꾸고 공백·하이픈 등 글자·숫자가 아닌 것을 뺀다 */
    public static String normalizeCode(String raw) {
        if (raw == null) return "";
        StringBuilder code = new StringBuilder();
        for (char ch : raw.toUpperCase(java.util.Locale.ROOT).toCharArray()) {
            if ((ch >= 'A' && ch <= 'Z') || (ch >= '0' && ch <= '9')) code.append(ch);
        }
        return code.toString();
    }

    public static boolean wellFormedCode(String normalized) {
        if (normalized.length() != CODE_LENGTH) return false;
        for (char ch : normalized.toCharArray()) if (CODE_ALPHABET.indexOf(ch) < 0) return false;
        return true;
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
