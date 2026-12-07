package com.whtngml.subscription_cancel_guide.service;

import com.whtngml.subscription_cancel_guide.domain.*;
import com.whtngml.subscription_cancel_guide.dto.*;
import com.whtngml.subscription_cancel_guide.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.text.Collator;
import java.text.Normalizer;
import java.util.*;
import java.util.stream.Collectors;

@Service @RequiredArgsConstructor @Transactional(readOnly = true)
public class CatalogService {
    private final SubscriptionRepository subscriptions;
    private final SubscriptionPlanRepository plans;
    private final ServiceSearchAliasRepository aliases;
    private final CategoryRepository categoryRepository;

    // 왼쪽 메뉴: 등록 순서대로, 서비스 수와 함께
    public List<CatalogCategory> categories() {
        Map<Long, Long> counts = subscriptions.findAllByOrderByNameAsc().stream()
                .collect(Collectors.groupingBy(s -> s.getCategory().getId(), Collectors.counting()));
        return categoryRepository.findAll(org.springframework.data.domain.Sort.by("id")).stream()
                .map(c -> new CatalogCategory(c.getSlug(), c.getName(), counts.getOrDefault(c.getId(), 0L)))
                .toList();
    }

    public List<CatalogCard> search(CatalogQuery query) {
        var prices = plans.findAllByActiveTrue().stream()
                .filter(p -> p.getMonthlyEquivalentKrw() != null)
                .collect(Collectors.groupingBy(p -> p.getSubscription().getId()));
        var names = aliases.findAll().stream().collect(Collectors.groupingBy(a -> a.getSubscription().getId()));
        List<CatalogCard> result = new ArrayList<>();
        for (Subscription service : subscriptions.findAllByOrderByNameAsc()) {
            if (!query.category().isEmpty() && !query.category().equals(service.getCategory().getSlug())) continue;
            String match = match(service, query.q(), names.getOrDefault(service.getId(), List.of()));
            if (match == null) continue;
            var amounts = prices.getOrDefault(service.getId(), List.of()).stream().map(SubscriptionPlan::getMonthlyEquivalentKrw).toList();
            BigDecimal min = amounts.stream().min(BigDecimal::compareTo).orElse(null);
            BigDecimal max = amounts.stream().max(BigDecimal::compareTo).orElse(null);
            result.add(new CatalogCard(service.getId(), service.getSlug(), service.getName(),
                    service.getIcon() == null ? null : service.getIcon().getId(), service.getBrandColor(),
                    service.getCategory().getName(), service.getDifficulty(), min, max, match));
        }
        Collator korean = Collator.getInstance(Locale.KOREA);
        Comparator<CatalogCard> byName = Comparator.comparing(CatalogCard::name, korean).thenComparing(CatalogCard::id);
        Comparator<CatalogCard> order = switch (query.sort()) {
            case "easy" -> Comparator.comparing(CatalogCard::difficulty, Comparator.nullsLast(Comparator.naturalOrder()));
            case "hard" -> Comparator.comparing(CatalogCard::difficulty, Comparator.nullsLast(Comparator.reverseOrder()));
            case "price-asc" -> Comparator.comparing(CatalogCard::minMonthlyKrw, Comparator.nullsLast(Comparator.naturalOrder()));
            case "price-desc" -> Comparator.comparing(CatalogCard::minMonthlyKrw, Comparator.nullsLast(Comparator.reverseOrder()));
            default -> byName;
        };
        result.sort(order.thenComparing(byName));
        return List.copyOf(result);
    }

    private String match(Subscription s, String q, List<ServiceSearchAlias> names) {
        if (q.isEmpty()) return "";
        String host = CatalogDomain.host(q);
        boolean looksLikeUrl = host != null || q.contains("://") || q.startsWith("www.");
        if (looksLikeUrl) {
            if (host != null) {
                for (var alias : names) {
                    if (alias.getType() != SearchAliasType.DOMAIN) continue;
                    String registered = CatalogDomain.host(alias.getValue());
                    if (registered != null && (host.equals(registered) || host.endsWith("." + registered))) return "사이트 주소 일치";
                }
            }
            // https:// 로 시작하는 확실한 주소만 주소로 끝낸다. "D.Point"처럼 점이 든 이름은 아래 이름 검색으로 이어간다
            if (q.contains("://") || q.contains("/")) return null;
        }
        String term = normalize(q);
        if (normalize(s.getName()).contains(term) || normalize(s.getSlug()).contains(term)) return "서비스 이름 일치";
        for (var alias : names) {
            if (alias.getType() != SearchAliasType.DOMAIN && normalize(alias.getValue()).contains(term)) return alias.getType().getLabel() + " 일치";
        }
        return null;
    }

    private String normalize(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT).replaceAll("\\s+", "");
    }
}
