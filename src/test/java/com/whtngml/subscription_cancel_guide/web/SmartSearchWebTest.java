package com.whtngml.subscription_cancel_guide.web;

import com.whtngml.subscription_cancel_guide.domain.SearchAliasType;
import com.whtngml.subscription_cancel_guide.domain.ServiceSearchAlias;
import com.whtngml.subscription_cancel_guide.repository.ServiceSearchAliasRepository;
import com.whtngml.subscription_cancel_guide.repository.SubscriptionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;

// 서비스 찾기 검색: 오타·영어 이름·자판 변환·운영사 (설계 2026-12-08-search-upgrade-design.md)
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class SmartSearchWebTest {

    @Autowired MockMvc mvc;
    @Autowired SubscriptionRepository services;
    @Autowired ServiceSearchAliasRepository aliases;

    @BeforeEach
    void aliases() {
        alias("netflix", SearchAliasType.SERVICE_NAME, "Netflix");
        alias("melon", SearchAliasType.COMPANY, "카카오엔터테인먼트");
    }

    private void alias(String slug, SearchAliasType type, String value) {
        ServiceSearchAlias alias = new ServiceSearchAlias(services.findBySlug(slug).orElseThrow());
        alias.update(type, value);
        aliases.save(alias);
    }

    @Test
    void typoShowsSuggestion() throws Exception {
        mvc.perform(get("/services").param("q", "넷플릭쓰"))
                .andExpect(content().string(containsString("/guide/netflix")))
                .andExpect(content().string(containsString("혹시 &#39;넷플릭스&#39;를 찾으셨나요?")));
    }

    @Test
    void englishKeysAndEnglishName() throws Exception {
        mvc.perform(get("/services").param("q", "sptvmfflrtm"))
                .andExpect(content().string(containsString("/guide/netflix")));
        mvc.perform(get("/services").param("q", "netflix"))
                .andExpect(content().string(containsString("다른 이름 일치 · Netflix")));
    }

    @Test
    void companyNameWithLegalMark() throws Exception {
        mvc.perform(get("/services").param("q", "(주)카카오엔터테인먼트"))
                .andExpect(content().string(containsString("/guide/melon")))
                .andExpect(content().string(containsString("운영사 일치 · 카카오엔터테인먼트")))
                .andExpect(content().string(not(containsString("/guide/netflix"))));
    }

    @Test
    void cardsFragmentUsesSameSearch() throws Exception {
        mvc.perform(get("/services/cards").param("q", "ㄴㅍㄹㅅ"))
                .andExpect(content().string(containsString("/guide/netflix")))
                .andExpect(content().string(containsString("초성 일치")));
    }

    @Test
    void statementStyleDomainFindsServiceByName() throws Exception {
        // 카드 명세서 표기(NETFLIX.COM)는 가맹점명 별칭이 없어도 앞 이름으로 찾는다
        mvc.perform(get("/services").param("q", "NETFLIX.COM"))
                .andExpect(content().string(containsString("/guide/netflix")));
    }

    @Test
    void searchDefaultsToRelevanceOrder() throws Exception {
        // 검색어가 있고 정렬을 고르지 않았으면 관련도순이 선택돼 있다
        mvc.perform(get("/services").param("q", "넷플"))
                .andExpect(content().string(org.hamcrest.Matchers.matchesPattern("(?s).*class=\"selected\"[^>]*>관련도순</a>.*")));
        mvc.perform(get("/services"))
                .andExpect(content().string(not(containsString("관련도순"))));
    }

    @Test
    void oldSearchPageMovesToServices() throws Exception {
        mvc.perform(get("/search").param("q", "넷플릭스"))
                .andExpect(redirectedUrl("/services?q=%EB%84%B7%ED%94%8C%EB%A6%AD%EC%8A%A4"));
    }
}
