package com.whtngml.subscription_cancel_guide.service;

import com.whtngml.subscription_cancel_guide.service.ServiceSearch.Candidate;
import com.whtngml.subscription_cancel_guide.service.ServiceSearch.Hit;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

// 서비스 검색: 같음·앞부분·포함·초성·자판 변환·오타 (설계 2026-12-08-search-upgrade-design.md)
class ServiceSearchTest {

    private static final long NETFLIX = 1, BAEMIN = 2, MELON = 3, TVING = 4, MELONG = 5;

    private final ServiceSearch search = new ServiceSearch();

    private final List<Candidate> candidates = List.of(
            new Candidate(NETFLIX, "넷플릭스", "넷플릭스", "서비스 이름"),
            new Candidate(NETFLIX, "넷플릭스", "Netflix", "다른 이름"),
            new Candidate(NETFLIX, "넷플릭스", "NETFLIX.COM", "가맹점명"),
            new Candidate(BAEMIN, "배민클럽", "배민클럽", "서비스 이름"),
            new Candidate(BAEMIN, "배민클럽", "우아한형제들", "운영사"),
            new Candidate(MELON, "멜론", "멜론", "서비스 이름"),
            new Candidate(MELON, "멜론", "카카오엔터테인먼트", "운영사"),
            new Candidate(TVING, "티빙", "티빙", "서비스 이름"));

    private Hit only(String query) {
        List<Hit> hits = search.rank(query, candidates);
        assertEquals(1, hits.size(), () -> query + " → " + hits);
        return hits.get(0);
    }

    @Test
    void prefixOfServiceName() {
        Hit hit = only("넷플릭");
        assertEquals(NETFLIX, hit.serviceId());
        assertEquals("서비스 이름 일치", hit.reason());
        assertFalse(hit.suggestion());
    }

    @Test
    void englishNameAlias() {
        Hit hit = only("netflix");
        assertEquals(NETFLIX, hit.serviceId());
        assertEquals("다른 이름 일치 · Netflix", hit.reason());
    }

    @Test
    void companyNameIgnoresLegalEntityMarks() {
        assertEquals("운영사 일치 · 우아한형제들", only("(주)우아한형제들").reason());
        assertEquals(MELON, only("카카오엔터테인먼트 주식회사").serviceId());
        assertEquals(BAEMIN, only("㈜ 우아한 형제들").serviceId());
    }

    @Test
    void initialConsonantsMatchFromTheStart() {
        List<Candidate> withDisney = new java.util.ArrayList<>(candidates);
        withDisney.add(new Candidate(6L, "디즈니플러스", "디즈니플러스", "서비스 이름"));
        // 디즈니플러스(ㄷㅈㄴㅍㄹㅅ) 중간에 ㄴㅍㄹㅅ가 있어도 앞부분이 아니면 찾지 않는다
        assertEquals(List.of(NETFLIX), search.rank("ㄴㅍㄹㅅ", withDisney).stream().map(Hit::serviceId).toList());
    }

    @Test
    void initialConsonants() {
        Hit hit = only("ㄴㅍㄹㅅ");
        assertEquals(NETFLIX, hit.serviceId());
        assertEquals("초성 일치", hit.reason());
    }

    @Test
    void hangulTypedWithEnglishKeys() {
        Hit hit = only("sptvmfflrtm");
        assertEquals(NETFLIX, hit.serviceId());
        assertEquals("'sptvmfflrtm'을(를) '넷플릭스'로 바꿔 찾았어요", hit.reason());
        assertFalse(hit.suggestion());
    }

    @Test
    void englishTypedWithHangulKeys() {
        assertEquals(NETFLIX, only("ㅜㄷㅅ리ㅑㅌ").serviceId());
    }

    @Test
    void typoBecomesSuggestion() {
        Hit hit = only("넷플릭쓰");
        assertEquals(NETFLIX, hit.serviceId());
        assertTrue(hit.suggestion());
        assertEquals("혹시 '넷플릭스'를 찾으셨나요?", hit.reason());
        // 치는 중인 앞부분에 오타가 있어도 찾는다
        assertEquals(NETFLIX, only("넷플맄").serviceId());
    }

    @Test
    void suggestionsOnlyWhenNothingMatchesDirectly() {
        List<Candidate> withSimilar = new java.util.ArrayList<>(candidates);
        withSimilar.add(new Candidate(MELONG, "멜롱", "멜롱", "서비스 이름"));
        // 정확히 찾은 결과가 있으면 비슷한 이름은 붙이지 않는다
        assertEquals(List.of(MELON), search.rank("멜론", withSimilar).stream().map(Hit::serviceId).toList());
        // 정확한 결과가 없으면 비슷한 이름을 제안한다 (멜룬→멜론은 자모 1개 차이, 멜롱은 2개라 허용 범위 밖)
        List<Hit> typo = search.rank("멜룬", withSimilar);
        assertEquals(List.of(MELON), typo.stream().map(Hit::serviceId).toList());
        assertTrue(typo.get(0).suggestion());
    }

    @Test
    void shortOrUnrelatedQueriesFindNothingFuzzy() {
        assertTrue(search.rank("zz", candidates).isEmpty());
        assertTrue(search.rank("주식회사", candidates).isEmpty());
        assertTrue(search.rank("ㅁ", candidates).isEmpty());
    }
}
