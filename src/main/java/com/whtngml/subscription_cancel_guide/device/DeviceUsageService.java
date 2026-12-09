package com.whtngml.subscription_cancel_guide.device;

import com.whtngml.subscription_cancel_guide.domain.DailyUsage;
import com.whtngml.subscription_cancel_guide.domain.DeviceToken;
import com.whtngml.subscription_cancel_guide.domain.IdentifierKind;
import com.whtngml.subscription_cancel_guide.domain.ServiceIdentifier;
import com.whtngml.subscription_cancel_guide.domain.UserSubscription;
import com.whtngml.subscription_cancel_guide.repository.DailyUsageRepository;
import com.whtngml.subscription_cancel_guide.repository.DeviceTokenRepository;
import com.whtngml.subscription_cancel_guide.repository.ServiceIdentifierRepository;
import com.whtngml.subscription_cancel_guide.repository.UserSubscriptionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 기기가 보내는 하루 단위 사용량을 내 구독에 저장한다 (설계 2026-12-09-device-usage-server-design.md 4장).
 * 받은 값의 내용은 로그에 남기지 않는다.
 */
@Service
@RequiredArgsConstructor
public class DeviceUsageService {
    public static final int MAX_ITEMS = 200;
    static final int DAYS = 7;
    static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    private final ServiceIdentifierRepository identifiers;
    private final UserSubscriptionRepository userSubscriptions;
    private final DailyUsageRepository usages;
    private final DeviceTokenRepository tokens;

    public record IdentifierView(IdentifierKind kind, String value, String serviceName) {
    }

    public record UsageItem(IdentifierKind kind, String value, LocalDate date, Integer usedMinutes, Integer launches) {
    }

    public record UsageResult(int saved, int ignored) {
    }

    /** 이 기기가 재야 할 식별자: 진행 중인 내 구독의 서비스 중, 기기 출처가 알아볼 수 있는 종류만 */
    @Transactional(readOnly = true)
    public List<IdentifierView> identifiers(DeviceToken token) {
        Map<Long, String> names = new LinkedHashMap<>();
        for (UserSubscription subscription : activeSubscriptions(token)) {
            names.putIfAbsent(subscription.getService().getId(), subscription.getService().getName());
        }
        if (names.isEmpty()) return List.of();
        return identifiers.findAllBySubscription_IdInAndKindIn(names.keySet(), token.getSource().kinds()).stream()
                .map(identifier -> new IdentifierView(identifier.getKind(), identifier.getValue(), names.get(identifier.getSubscription().getId())))
                .toList();
    }

    @Transactional
    public UsageResult save(DeviceToken token, List<UsageItem> items) {
        if (items == null || items.size() > MAX_ITEMS) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "한 번에 " + MAX_ITEMS + "개까지 보낼 수 있어요.");
        }
        LocalDate today = LocalDate.now(SEOUL);
        List<UserSubscription> mine = activeSubscriptions(token);
        Map<String, Totals> totals = new LinkedHashMap<>();
        int saved = 0;
        for (UsageItem item : items) {
            Optional<UserSubscription> target = valid(item, token, today) ? subscriptionOf(item, mine) : Optional.empty();
            if (target.isEmpty()) continue;
            totals.computeIfAbsent(target.get().getId() + "/" + item.date(), key -> new Totals(target.get(), item.date())).add(item);
            saved++;
        }
        for (Totals total : totals.values()) {
            DailyUsage usage = usages.findByUserSubscriptionAndDateAndSource(total.subscription, total.date, token.getSource())
                    .orElseGet(() -> new DailyUsage(total.subscription, total.date, token.getSource()));
            usage.overwrite(total.minutes, total.launches);
            usages.save(usage);
        }
        tokens.findById(token.getId()).ifPresent(DeviceToken::seen);
        return new UsageResult(saved, items.size() - saved);
    }

    @Transactional(readOnly = true)
    public List<DailyUsage> recent(UserSubscription subscription, int days) {
        return usages.findAllByUserSubscriptionAndDateGreaterThanEqualOrderByDateAsc(subscription, LocalDate.now(SEOUL).minusDays(days - 1L));
    }

    private static boolean valid(UsageItem item, DeviceToken token, LocalDate today) {
        if (item == null || item.kind() == null || item.date() == null || item.value() == null) return false;
        if (!token.getSource().kinds().contains(item.kind())) return false;
        if (item.date().isAfter(today) || item.date().isBefore(today.minusDays(DAYS - 1L))) return false;
        if (item.usedMinutes() == null && item.launches() == null) return false;
        if (item.usedMinutes() != null && (item.usedMinutes() < 0 || item.usedMinutes() > 1440)) return false;
        return item.launches() == null || (item.launches() >= 0 && item.launches() <= 10000);
    }

    private Optional<UserSubscription> subscriptionOf(UsageItem item, List<UserSubscription> mine) {
        Optional<ServiceIdentifier> identifier = identifiers.findByKindAndValue(item.kind(), IdentifierKind.normalize(item.kind(), item.value()));
        return identifier.flatMap(found -> mine.stream()
                .filter(subscription -> subscription.getService().getId().equals(found.getSubscription().getId()))
                .findFirst());
    }

    private List<UserSubscription> activeSubscriptions(DeviceToken token) {
        return userSubscriptions.findAllByOwner_IdOrderByNextBillingDateAsc(token.getOwner().getId()).stream()
                .filter(subscription -> subscription.isActive() && subscription.getService() != null)
                .toList();
    }

    // 같은 구독·날짜에 식별자 여러 개(앱 + 사이트)가 오면 더한다
    private static final class Totals {
        private final UserSubscription subscription;
        private final LocalDate date;
        private Integer minutes;
        private Integer launches;

        private Totals(UserSubscription subscription, LocalDate date) {
            this.subscription = subscription;
            this.date = date;
        }

        private void add(UsageItem item) {
            if (item.usedMinutes() != null) minutes = Math.min(1440, (minutes == null ? 0 : minutes) + item.usedMinutes());
            if (item.launches() != null) launches = (launches == null ? 0 : launches) + item.launches();
        }
    }
}
