package com.whtngml.subscriptionusage;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * 구독 안내도 서버의 기기 API(/api/device/**) 호출. 화면 스레드가 아닌 곳에서 불러야 한다.
 */
final class DeviceApi {

    static final class ApiException extends Exception {
        final int status;

        ApiException(int status, String message) {
            super(message);
            this.status = status;
        }
    }

    /** 서버가 알려 준 수집 대상 하나 */
    static final class Target {
        final String packageName;
        final String serviceName;

        Target(String packageName, String serviceName) {
            this.packageName = packageName;
            this.serviceName = serviceName;
        }
    }

    private final String server;

    DeviceApi(String server) {
        this.server = server;
    }

    /** 연결 코드로 기기 토큰을 받는다 */
    String pair(String code, String deviceName) throws IOException, ApiException, JSONException {
        JSONObject body = new JSONObject().put("code", code).put("source", "ANDROID").put("deviceName", deviceName);
        Response response = call("POST", "/api/device/pair", body.toString(), null);
        if (response.status != 201) throw new ApiException(response.status, errorOf(response));
        return new JSONObject(response.body).getString("token");
    }

    List<Target> targets(String token) throws IOException, ApiException, JSONException {
        Response response = call("GET", "/api/device/identifiers", null, token);
        if (response.status != 200) throw new ApiException(response.status, errorOf(response));
        JSONArray array = new JSONArray(response.body);
        List<Target> targets = new ArrayList<>();
        for (int i = 0; i < array.length(); i++) {
            JSONObject item = array.getJSONObject(i);
            if ("ANDROID_PACKAGE".equals(item.optString("kind"))) {
                targets.add(new Target(item.getString("value"), item.optString("serviceName", item.getString("value"))));
            }
        }
        return targets;
    }

    /** 하루 단위 사용량을 보낸다. 돌려주는 값은 [저장, 버림] 개수 */
    int[] sendUsage(String token, JSONArray items) throws IOException, ApiException, JSONException {
        Response response = call("POST", "/api/device/usage", new JSONObject().put("items", items).toString(), token);
        if (response.status != 200) throw new ApiException(response.status, errorOf(response));
        JSONObject result = new JSONObject(response.body);
        return new int[]{result.optInt("saved"), result.optInt("ignored")};
    }

    void unpair(String token) throws IOException {
        call("DELETE", "/api/device", null, token);
    }

    private static final class Response {
        final int status;
        final String body;

        Response(int status, String body) {
            this.status = status;
            this.body = body;
        }
    }

    private Response call(String method, String path, String json, String token) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(server + path).openConnection();
        try {
            connection.setRequestMethod(method);
            connection.setConnectTimeout(10_000);
            connection.setReadTimeout(20_000);
            connection.setRequestProperty("Accept", "application/json");
            if (token != null) connection.setRequestProperty("Authorization", "Bearer " + token);
            if (json != null) {
                connection.setDoOutput(true);
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                try (OutputStream out = connection.getOutputStream()) {
                    out.write(json.getBytes(StandardCharsets.UTF_8));
                }
            }
            int status = connection.getResponseCode();
            InputStream in = status >= 400 ? connection.getErrorStream() : connection.getInputStream();
            return new Response(status, in == null ? "" : read(in));
        } finally {
            connection.disconnect();
        }
    }

    private static String read(InputStream in) throws IOException {
        try (in) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int n;
            while ((n = in.read(buffer)) > 0) out.write(buffer, 0, n);
            return out.toString(StandardCharsets.UTF_8.name());
        }
    }

    private static String errorOf(Response response) {
        try {
            return new JSONObject(response.body).optString("error", "서버 오류 (" + response.status + ")");
        } catch (JSONException e) {
            return "서버 오류 (" + response.status + ")";
        }
    }
}
