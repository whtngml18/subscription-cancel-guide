package com.whtngml.subscription_cancel_guide.web;

import com.whtngml.subscription_cancel_guide.domain.SearchAliasType;
import com.whtngml.subscription_cancel_guide.domain.SearchMiss;
import com.whtngml.subscription_cancel_guide.repository.SearchMissRepository;
import com.whtngml.subscription_cancel_guide.repository.ServiceSearchAliasRepository;
import com.whtngml.subscription_cancel_guide.repository.SubscriptionRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 결과가 0건인 검색어 기록 (설계 2026-12-08-search-upgrade-design.md 4장)
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class SearchMissTest {

    @Autowired MockMvc mvc;
    @Autowired SearchMissRepository misses;
    @Autowired ServiceSearchAliasRepository aliases;
    @Autowired SubscriptionRepository services;

    @Test
    void confirmedSearchWithNoResultIsCounted() throws Exception {
        mvc.perform(get("/services").param("q", "라프텔"));
        mvc.perform(get("/services").param("q", " 라프 텔 "));
        SearchMiss miss = misses.findByQuery("라프텔").orElseThrow();
        assertEquals(2, miss.getCount());
    }

    @Test
    void liveTypingIsNotCountedButSubmitIs() throws Exception {
        mvc.perform(get("/services/cards").param("q", "라프"));
        assertTrue(misses.findByQuery("라프").isEmpty());
        mvc.perform(get("/services/cards").param("q", "라프텔").param("record", "1"));
        assertEquals(1, misses.findByQuery("라프텔").orElseThrow().getCount());
    }

    @Test
    void foundLongOrAddressQueriesAreNotCounted() throws Exception {
        mvc.perform(get("/services").param("q", "넷플릭스"));
        mvc.perform(get("/services").param("q", "가".repeat(51)));
        mvc.perform(get("/services").param("q", "https://unknown.example/path"));
        assertEquals(0, misses.count());
    }

    @Test
    void adminPageRequiresAdmin() throws Exception {
        mvc.perform(get("/admin/search-misses")).andExpect(redirectedUrl("/admin/login"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminSeesMissesAndAddsAlias() throws Exception {
        mvc.perform(get("/services").param("q", "넷플엑스"));
        mvc.perform(get("/services").param("q", "laftel"));
        mvc.perform(get("/admin/search-misses")).andExpect(status().isOk())
                .andExpect(content().string(containsString("laftel")))
                .andExpect(content().string(containsString("/admin/guides/new?name=laftel")));

        SearchMiss miss = misses.findByQuery("laftel").orElseThrow();
        Long melon = services.findBySlug("melon").orElseThrow().getId();
        mvc.perform(post("/admin/search-misses/{id}/alias", miss.getId()).with(csrf())
                        .param("subscriptionId", melon.toString()).param("type", "SERVICE_NAME"))
                .andExpect(redirectedUrl("/admin/search-misses"));
        assertTrue(misses.findByQuery("laftel").isEmpty());
        assertTrue(aliases.findAllBySubscription_IdOrderById(melon).stream()
                .anyMatch(a -> a.getType() == SearchAliasType.SERVICE_NAME && a.getValue().equals("laftel")));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void newServiceFormIsPrefilledFromMiss() throws Exception {
        mvc.perform(get("/admin/guides/new").param("name", "라프텔"))
                .andExpect(content().string(containsString("value=\"라프텔\"")));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminDismissesMiss() throws Exception {
        mvc.perform(get("/services").param("q", "아무서비스"));
        SearchMiss miss = misses.findByQuery("아무서비스").orElseThrow();
        mvc.perform(post("/admin/search-misses/{id}/delete", miss.getId()).with(csrf()))
                .andExpect(redirectedUrl("/admin/search-misses"));
        assertTrue(misses.findById(miss.getId()).isEmpty());
    }
}
