package com.whtngml.subscription_cancel_guide.web;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 서비스 찾기 화면 (/services) 과 입력할 때 바꿔 끼우는 카드 조각 (/services/cards)
// 예시 데이터 data.sql: OTT 넷플릭스·티빙, 음악 멜론
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class CatalogPagesTest {
    @Autowired MockMvc mvc;

    @Test
    void fullPageShowsCategoriesSearchSortAndCards() throws Exception {
        mvc.perform(get("/services"))
                .andExpect(status().isOk())
                .andExpect(content().string(allOf(
                        containsString("구독 서비스 찾기"),
                        containsString("href=\"/services?category=music\""),
                        containsString("name=\"q\""),
                        containsString("name=\"sort\""),
                        containsString("넷플릭스"),
                        containsString("멜론"),
                        containsString("href=\"/guide/netflix\""),
                        containsString("가격 확인 필요"))));
    }

    @Test
    void categoryLimitsCardsUntilSearchTermIsGiven() throws Exception {
        mvc.perform(get("/services").param("category", "music"))
                .andExpect(status().isOk())
                .andExpect(content().string(allOf(containsString("멜론"), not(containsString("넷플릭스</h3>")))));
        mvc.perform(get("/services").param("category", "music").param("q", "넷플릭스"))
                .andExpect(status().isOk())
                .andExpect(content().string(allOf(containsString("넷플릭스</h3>"), containsString("전체 서비스 검색 결과"))));
    }

    @Test
    void cardsFragmentUsesSameSearchWithoutPageChrome() throws Exception {
        mvc.perform(get("/services/cards").param("q", "멜론"))
                .andExpect(status().isOk())
                .andExpect(content().string(allOf(containsString("멜론</h3>"), not(containsString("<html")),
                        not(containsString("넷플릭스</h3>")))));
    }

    @Test
    void emptyResultAndHtmlInSearchTermAreSafe() throws Exception {
        mvc.perform(get("/services").param("q", "<script>alert(1)</script>"))
                .andExpect(status().isOk())
                .andExpect(content().string(allOf(containsString("검색 결과가 없어요"),
                        not(containsString("<script>alert(1)</script>")))));
    }

    @Test
    void unknownCategoryAndSortFallBackToWholeList() throws Exception {
        mvc.perform(get("/services").param("category", "nothing").param("sort", "weird"))
                .andExpect(status().isOk())
                .andExpect(content().string(allOf(containsString("넷플릭스</h3>"), containsString("멜론</h3>"))));
    }
}
