package com.whtngml.subscriptionusage;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * 앱이 기억하는 값: 서버 주소, 기기 토큰, 동의 여부, 마지막 전송 결과.
 * 앱 전용 저장소(다른 앱이 읽을 수 없음)에 둔다.
 */
final class Prefs {
    static final String DEFAULT_SERVER = "https://app-production-4190b84b.up.railway.app";

    private static final String NAME = "device";
    private final SharedPreferences prefs;

    Prefs(Context context) {
        prefs = context.getApplicationContext().getSharedPreferences(NAME, Context.MODE_PRIVATE);
    }

    String server() {
        return prefs.getString("server", DEFAULT_SERVER);
    }

    String token() {
        return prefs.getString("token", null);
    }

    boolean linked() {
        return token() != null;
    }

    void link(String token, String deviceName) {
        prefs.edit().putString("token", token).putString("deviceName", deviceName).apply();
    }

    String deviceName() {
        return prefs.getString("deviceName", "");
    }

    boolean consented() {
        return prefs.getBoolean("consented", false);
    }

    void consent() {
        prefs.edit().putBoolean("consented", true).apply();
    }

    void saveResult(String result) {
        prefs.edit().putString("lastResult", result).putLong("lastSentAt", System.currentTimeMillis()).apply();
    }

    String lastResult() {
        return prefs.getString("lastResult", null);
    }

    long lastSentAt() {
        return prefs.getLong("lastSentAt", 0);
    }

    /** 연결 해제: 토큰·동의·결과를 모두 지운다 */
    void clear() {
        prefs.edit().clear().apply();
    }
}
