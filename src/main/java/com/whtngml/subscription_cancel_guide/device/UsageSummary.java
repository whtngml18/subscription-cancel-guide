package com.whtngml.subscription_cancel_guide.device;

import com.whtngml.subscription_cancel_guide.domain.DailyUsage;
import com.whtngml.subscription_cancel_guide.domain.DeviceSource;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 사용 기록 화면의 기기 기록 요약. 사용한 날은 어느 출처든 쓴 날(같은 날 두 출처는 하루),
 * 분은 분을 주는 출처의 합(하나도 없으면 null — 아이폰 단축어는 분이 없다).
 */
public record UsageSummary(int usedDays, Integer minutes, int launches, List<SourceLine> sources) {

    public record SourceLine(DeviceSource source, int usedDays, Integer minutes, int launches) {
        public String minutesLabel() {
            return UsageSummary.label(minutes);
        }
    }

    public static UsageSummary of(List<DailyUsage> usages) {
        Set<LocalDate> days = new HashSet<>();
        Integer minutes = null;
        int launches = 0;
        Map<DeviceSource, List<DailyUsage>> bySource = new EnumMap<>(DeviceSource.class);
        for (DailyUsage usage : usages) {
            bySource.computeIfAbsent(usage.getSource(), key -> new ArrayList<>()).add(usage);
            if (usage.used()) days.add(usage.getDate());
            if (usage.getUsedMinutes() != null) minutes = (minutes == null ? 0 : minutes) + usage.getUsedMinutes();
            if (usage.getLaunches() != null) launches += usage.getLaunches();
        }
        List<SourceLine> lines = new ArrayList<>();
        bySource.forEach((source, rows) -> {
            Set<LocalDate> sourceDays = new HashSet<>();
            Integer sourceMinutes = null;
            int sourceLaunches = 0;
            for (DailyUsage row : rows) {
                if (row.used()) sourceDays.add(row.getDate());
                if (row.getUsedMinutes() != null) sourceMinutes = (sourceMinutes == null ? 0 : sourceMinutes) + row.getUsedMinutes();
                if (row.getLaunches() != null) sourceLaunches += row.getLaunches();
            }
            lines.add(new SourceLine(source, sourceDays.size(), sourceMinutes, sourceLaunches));
        });
        return new UsageSummary(days.size(), minutes, launches, List.copyOf(lines));
    }

    public boolean empty() {
        return sources.isEmpty();
    }

    public String minutesLabel() {
        return label(minutes);
    }

    static String label(Integer minutes) {
        if (minutes == null) return null;
        int hours = minutes / 60;
        int rest = minutes % 60;
        if (hours == 0) return rest + "분";
        return rest == 0 ? hours + "시간" : hours + "시간 " + rest + "분";
    }
}
