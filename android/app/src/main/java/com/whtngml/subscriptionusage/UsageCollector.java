package com.whtngml.subscriptionusage;

import android.app.AppOpsManager;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.os.Build;
import android.os.Process;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * 휴대폰의 사용 기록(디지털 웰빙과 같은 값)에서 서버가 알려 준 앱만 골라 날짜별 사용 시간과 실행 횟수를 센다.
 * 화면이 앞에 나온 때(ACTIVITY_RESUMED)부터 들어간 때(ACTIVITY_PAUSED)까지를 더하고, 자정을 넘으면 날짜를 나눈다.
 * 기기의 다른 앱 정보는 서버로 보내지 않는다.
 */
final class UsageCollector {
    static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    /** 하루치 값 */
    static final class Day {
        long millis;
        int launches;

        int minutes() {
            return (int) Math.min(1440, Math.round(millis / 60000.0));
        }
    }

    private UsageCollector() {
    }

    /** 사용 기록 접근이 허용됐는지 */
    static boolean permitted(Context context) {
        AppOpsManager appOps = (AppOpsManager) context.getSystemService(Context.APP_OPS_SERVICE);
        int mode = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                ? appOps.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.getPackageName())
                : appOps.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.getPackageName());
        return mode == AppOpsManager.MODE_ALLOWED;
    }

    /** 오늘 포함 최근 days일, 패키지 → (날짜 → 값). 대상 앱을 하루도 안 썼어도 0으로 채운다 */
    static Map<String, Map<LocalDate, Day>> collect(Context context, Set<String> packages, int days) {
        LocalDate today = LocalDate.now(SEOUL);
        long start = today.minusDays(days - 1L).atStartOfDay(SEOUL).toInstant().toEpochMilli();
        long end = System.currentTimeMillis();

        Map<String, Map<LocalDate, Day>> result = new HashMap<>();
        for (String pkg : packages) {
            Map<LocalDate, Day> byDate = new TreeMap<>();
            for (int i = days - 1; i >= 0; i--) byDate.put(today.minusDays(i), new Day());
            result.put(pkg, byDate);
        }

        UsageStatsManager manager = (UsageStatsManager) context.getSystemService(Context.USAGE_STATS_SERVICE);
        UsageEvents events = manager.queryEvents(start, end);
        UsageEvents.Event event = new UsageEvents.Event();
        Map<String, Long> openSince = new HashMap<>(); // "패키지/화면" → 앞에 나온 시각
        String lastForeground = null;
        while (events.hasNextEvent()) {
            events.getNextEvent(event);
            String pkg = event.getPackageName();
            String key = pkg + "/" + event.getClassName();
            long time = event.getTimeStamp();
            int type = event.getEventType();
            if (type == UsageEvents.Event.ACTIVITY_RESUMED) {
                if (packages.contains(pkg)) {
                    if (!pkg.equals(lastForeground)) day(result, pkg, time).launches++;
                    openSince.putIfAbsent(key, time);
                }
                lastForeground = pkg;
            } else if (type == UsageEvents.Event.ACTIVITY_PAUSED || type == UsageEvents.Event.ACTIVITY_STOPPED) {
                Long since = openSince.remove(key);
                if (since != null) add(result, pkg, since, time);
            }
        }
        // 지금 앞에 떠 있는 화면은 지금까지 쓴 것으로 센다
        for (Map.Entry<String, Long> open : openSince.entrySet()) {
            String pkg = open.getKey().substring(0, open.getKey().indexOf('/'));
            add(result, pkg, open.getValue(), end);
        }
        return result;
    }

    private static Day day(Map<String, Map<LocalDate, Day>> result, String pkg, long time) {
        LocalDate date = Instant.ofEpochMilli(time).atZone(SEOUL).toLocalDate();
        return result.get(pkg).computeIfAbsent(date, ignored -> new Day());
    }

    // from~to 사이 시간을 날짜별로 나눠 더한다
    private static void add(Map<String, Map<LocalDate, Day>> result, String pkg, long from, long to) {
        Map<LocalDate, Day> byDate = result.get(pkg);
        if (byDate == null) return;
        while (from < to) {
            LocalDate date = Instant.ofEpochMilli(from).atZone(SEOUL).toLocalDate();
            long dayEnd = date.plusDays(1).atStartOfDay(SEOUL).toInstant().toEpochMilli();
            long segmentEnd = Math.min(to, dayEnd);
            Day day = byDate.get(date);
            if (day != null) day.millis += segmentEnd - from;
            from = segmentEnd;
        }
    }
}
