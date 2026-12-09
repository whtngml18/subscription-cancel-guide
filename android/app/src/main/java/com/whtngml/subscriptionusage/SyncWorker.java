package com.whtngml.subscriptionusage;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import org.json.JSONArray;
import org.json.JSONObject;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * 하루 한 번 지난 7일 사용량을 서버로 보낸다(같은 날 값은 서버가 덮어씀). "지금 보내기"도 같은 일을 한다.
 */
public class SyncWorker extends Worker {
    static final String DAILY = "daily-usage-sync";
    static final int DAYS = 7;

    public SyncWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    static void scheduleDaily(Context context) {
        PeriodicWorkRequest request = new PeriodicWorkRequest.Builder(SyncWorker.class, 1, TimeUnit.DAYS).build();
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(DAILY, ExistingPeriodicWorkPolicy.KEEP, request);
    }

    static void cancelDaily(Context context) {
        WorkManager.getInstance(context).cancelUniqueWork(DAILY);
    }

    @NonNull
    @Override
    public Result doWork() {
        Prefs prefs = new Prefs(getApplicationContext());
        String result = sync(getApplicationContext(), prefs);
        prefs.saveResult(result);
        return Result.success();
    }

    /** 보내고 결과 문장을 돌려준다 */
    static String sync(Context context, Prefs prefs) {
        if (!prefs.linked()) return "연결되지 않았어요.";
        if (!UsageCollector.permitted(context)) return "사용 기록 접근이 꺼져 있어요.";
        DeviceApi api = new DeviceApi(prefs.server());
        try {
            List<DeviceApi.Target> targets = api.targets(prefs.token());
            if (targets.isEmpty()) return "보낼 구독 앱이 없어요. 내 구독에 서비스를 등록해 주세요.";
            Set<String> packages = new HashSet<>();
            for (DeviceApi.Target target : targets) packages.add(target.packageName);
            Map<String, Map<LocalDate, UsageCollector.Day>> usage = UsageCollector.collect(context, packages, DAYS);
            JSONArray items = new JSONArray();
            long totalMinutes = 0;
            for (Map.Entry<String, Map<LocalDate, UsageCollector.Day>> app : usage.entrySet()) {
                for (Map.Entry<LocalDate, UsageCollector.Day> day : app.getValue().entrySet()) {
                    items.put(new JSONObject()
                            .put("kind", "ANDROID_PACKAGE")
                            .put("value", app.getKey())
                            .put("date", day.getKey().toString())
                            .put("usedMinutes", day.getValue().minutes())
                            .put("launches", day.getValue().launches));
                    totalMinutes += day.getValue().minutes();
                }
            }
            int[] saved = api.sendUsage(prefs.token(), items);
            return "앱 " + targets.size() + "개, 최근 7일 " + totalMinutes + "분을 보냈어요. (저장 " + saved[0] + "건)";
        } catch (DeviceApi.ApiException e) {
            if (e.status == 401) return "연결이 해제됐어요. 다시 연결해 주세요.";
            return "보내지 못했어요: " + e.getMessage();
        } catch (Exception e) {
            return "보내지 못했어요. 인터넷 연결을 확인해 주세요.";
        }
    }
}
