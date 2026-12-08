package com.whtngml.subscription_cancel_guide.service;

import com.whtngml.subscription_cancel_guide.domain.*;
import com.whtngml.subscription_cancel_guide.dto.*;
import com.whtngml.subscription_cancel_guide.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.text.Collator;
import java.util.*;
import java.util.stream.Collectors;

@Service @RequiredArgsConstructor @Transactional(readOnly = true)
public class CatalogService {
    private final SubscriptionRepository subscriptions;
    private final SubscriptionPlanRepository plans;
    private final ServiceSearchAliasRepository aliases;
    private final CategoryRepository categoryRepository;
    private final ServiceSearch serviceSearch;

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
        List<Subscription> all = subscriptions.findAllByOrderByNameAsc().stream()
                .filter(s -> query.category().isEmpty() || query.category().equals(s.getCategory().getSlug()))
                .toList();
        Map<Long, ServiceSearch.Hit> hits = hits(query.q(), all, names);

        List<CatalogCard> result = new ArrayList<>();
        for (Subscription service : all) {
            ServiceSearch.Hit hit = hits.get(service.getId());
            if (!query.q().isEmpty() && hit == null) continue;
            var amounts = prices.getOrDefault(service.getId(), List.of()).stream().map(SubscriptionPlan::getMonthlyEquivalentKrw).toList();
            BigDecimal min = amounts.stream().min(BigDecimal::compareTo).orElse(null);
            BigDecimal max = amounts.stream().max(BigDecimal::compareTo).orElse(null);
            result.add(new CatalogCard(service.getId(), service.getSlug(), service.getName(),
                    service.getIcon() == null ? null : service.getIcon().getId(), service.getBrandColor(),
                    service.getCategory().getName(), service.getDifficulty(), min, max,
                    hit == null ? "" : hit.reason(), hit != null && hit.suggestion(), hit == null ? 0 : hit.score()));
        }
        Collator korean = Collator.getInstance(Locale.KOREA);
        Comparator<CatalogCard> byName = Comparator.comparing(CatalogCard::name, korean).thenComparing(CatalogCard::id);
        Comparator<CatalogCard> order = switch (query.sort()) {
            case "easy" -> Comparator.comparing(CatalogCard::difficulty, Comparator.nullsLast(Comparator.naturalOrder()));
            case "hard" -> Comparator.comparing(CatalogCard::difficulty, Comparator.nullsLast(Comparator.reverseOrder()));
            case "price-asc" -> Comparator.comparing(CatalogCard::minMonthlyKrw, Comparator.nullsLast(Comparator.naturalOrder()));
            case "price-desc" -> Comparator.comparing(CatalogCard::minMonthlyKrw, Comparator.nullsLast(Comparator.reverseOrder()));
            case "relevance" -> Comparator.comparingInt(CatalogCard::score).reversed();
            default -> byName;
        };
        // 오타로 찾은 "혹시 ~?" 결과는 어떤 정렬에서도 정확히 찾은 결과 뒤에 둔다
        result.sort(Comparator.comparing(CatalogCard::suggestion).thenComparing(order).thenComparing(byName));
        return List.copyOf(result);
    }

    // 검색어가 주소 모양이면 사이트 주소 별칭과 비교하고, 아니면 이름·별칭 검색(ServiceSearch)
    private Map<Long, ServiceSearch.Hit> hits(String q, List<Subscription> services, Map<Long, List<ServiceSearchAlias>> names) {
        Map<Long, ServiceSearch.Hit> result = new HashMap<>();
        if (q.isEmpty()) return result;
        String host = CatalogDomain.host(q);
        boolean looksLikeUrl = host != null || q.contains("://") || q.startsWith("www.");
        if (looksLikeUrl && host != null) {
            for (Subscription service : services) {
                for (var alias : names.getOrDefault(service.getId(), List.of())) {
                    if (alias.getType() != SearchAliasType.DOMAIN) continue;
                    String registered = CatalogDomain.host(alias.getValue());
                    if (registered != null && (host.equals(registered) || host.endsWith("." + registered))) {
                        result.put(service.getId(), new ServiceSearch.Hit(service.getId(), 100, "사이트 주소 일치", false));
                    }
                }
            }
        }
        // https:// 로 시작하는 확실한 주소만 주소로 끝낸다. "D.Point"처럼 점이 든 이름은 이름 검색으로 이어간다
        if (looksLikeUrl && (q.contains("://") || q.contains("/"))) return result;

        List<ServiceSearch.Candidate> candidates = new ArrayList<>();
        for (Subscription service : services) {
            candidates.add(new ServiceSearch.Candidate(service.getId(), service.getName(), service.getName(), "서비스 이름"));
            for (var alias : names.getOrDefault(service.getId(), List.of())) {
                if (alias.getType() == SearchAliasType.DOMAIN) continue;
                candidates.add(new ServiceSearch.Candidate(service.getId(), service.getName(), alias.getValue(), alias.getType().getLabel()));
            }
            // 내부 주소 이름(slug)은 사용자가 모르는 값이라 점수가 같으면 별칭이 이유로 보이도록 마지막에 둔다
            candidates.add(new ServiceSearch.Candidate(service.getId(), service.getName(), service.getSlug(), "서비스 이름"));
        }
        for (ServiceSearch.Hit hit : serviceSearch.rank(q, candidates)) result.putIfAbsent(hit.serviceId(), hit);
        // 카드 명세서의 NETFLIX.COM 같은 표기: 아무것도 못 찾았으면 주소의 앞 이름(netflix)으로 한 번 더 찾는다
        if (result.isEmpty() && host != null) {
            String name = host.startsWith("www.") ? host.substring(4) : host;
            int dot = name.indexOf('.');
            if (dot > 0) {
                for (ServiceSearch.Hit hit : serviceSearch.rank(name.substring(0, dot), candidates)) result.putIfAbsent(hit.serviceId(), hit);
            }
        }
        return result;
    }
}
