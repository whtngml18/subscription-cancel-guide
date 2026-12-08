package com.whtngml.subscription_cancel_guide.service;

import com.whtngml.subscription_cancel_guide.domain.SearchAliasType;
import com.whtngml.subscription_cancel_guide.domain.SearchMiss;
import com.whtngml.subscription_cancel_guide.domain.ServiceSearchAlias;
import com.whtngml.subscription_cancel_guide.repository.SearchMissRepository;
import com.whtngml.subscription_cancel_guide.repository.ServiceSearchAliasRepository;
import com.whtngml.subscription_cancel_guide.repository.SubscriptionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** 결과가 0건인 검색어 기록과 관리자 처리 (설계 2026-12-08-search-upgrade-design.md 4장) */
@Service
@RequiredArgsConstructor
public class SearchMissService {

    static final int MAX_LENGTH = 50;

    private final SearchMissRepository misses;
    private final ServiceSearchAliasRepository aliases;
    private final SubscriptionRepository services;

    /** 50자 넘는 검색어와 주소 모양은 기록하지 않는다 */
    @Transactional
    public void record(String raw) {
        String sample = raw == null ? "" : raw.strip();
        if (sample.isEmpty() || sample.length() > MAX_LENGTH) return;
        if (sample.contains("://") || sample.contains("/") || CatalogDomain.host(sample) != null) return;
        String query = ServiceSearch.normalize(sample);
        if (query.isEmpty()) return;
        misses.findByQuery(query).ifPresentOrElse(miss -> miss.hit(sample), () -> misses.save(new SearchMiss(query, sample)));
    }

    @Transactional(readOnly = true)
    public List<SearchMiss> top() {
        return misses.findTop100ByOrderByCountDescLastSeenAtDesc();
    }

    /** 검색어를 서비스의 별칭으로 추가하고 기록에서 지운다 */
    @Transactional
    public void addAsAlias(Long missId, Long subscriptionId, SearchAliasType type) {
        if (type == SearchAliasType.DOMAIN) throw new IllegalArgumentException("사이트 주소는 요금제·검색 표기 화면에서 추가해 주세요.");
        SearchMiss miss = misses.findById(missId).orElseThrow();
        ServiceSearchAlias alias = new ServiceSearchAlias(services.findById(subscriptionId).orElseThrow());
        alias.update(type, miss.getSample());
        aliases.save(alias);
        misses.delete(miss);
    }

    @Transactional
    public void delete(Long missId) {
        misses.deleteById(missId);
    }
}
