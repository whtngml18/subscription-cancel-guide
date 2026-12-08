package com.whtngml.subscription_cancel_guide.web;

import com.whtngml.subscription_cancel_guide.ai.AliasSuggestionClient;
import com.whtngml.subscription_cancel_guide.ai.AliasSuggestionClient.AliasSuggestions;
import com.whtngml.subscription_cancel_guide.domain.SearchAliasType;
import com.whtngml.subscription_cancel_guide.domain.ServiceSearchAlias;
import com.whtngml.subscription_cancel_guide.repository.ServiceSearchAliasRepository;
import com.whtngml.subscription_cancel_guide.repository.SubscriptionRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 관리자 AI 별칭 후보: 확인 표시와 함께 보여 주고, 관리자가 체크한 것만 저장한다
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@WithMockUser(roles = "ADMIN")
class AliasSuggestionWebTest {

    @Autowired MockMvc mvc;
    @Autowired SubscriptionRepository services;
    @Autowired ServiceSearchAliasRepository aliases;
    @MockitoBean AliasSuggestionClient suggester;

    private Long melon() {
        return services.findBySlug("melon").orElseThrow().getId();
    }

    @Test
    void buttonHiddenWithoutAi() throws Exception {
        when(suggester.isAvailable()).thenReturn(false);
        mvc.perform(get("/admin/guides/{id}/catalog", melon()))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("AI로 별칭 후보 받기"))));
    }

    @Test
    void suggestionsAppearAsUncheckedRowsWithoutDuplicates() throws Exception {
        ServiceSearchAlias existing = new ServiceSearchAlias(services.findById(melon()).orElseThrow());
        existing.update(SearchAliasType.SERVICE_NAME, "Melon");
        aliases.save(existing);
        when(suggester.isAvailable()).thenReturn(true);
        when(suggester.suggest(anyString(), any(), any())).thenReturn(new AliasSuggestions(
                List.of("Melon", "MelOn Music"), List.of("카카오엔터테인먼트"), List.of(), List.of("로엔")));

        mvc.perform(get("/admin/guides/{id}/catalog", melon()).param("suggest", "1"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("AI로 별칭 후보 받기")))
                .andExpect(content().string(containsString("AI 후보 · 확인 필요")))
                .andExpect(content().string(containsString("value=\"MelOn Music\"")))
                .andExpect(content().string(containsString("value=\"카카오엔터테인먼트\"")))
                .andExpect(content().string(containsString("value=\"로엔\"")))
                // 이미 등록된 Melon은 다시 넣지 않는다 (기존 줄 1개만)
                .andExpect(content().string(org.hamcrest.Matchers.matchesPattern("(?s)(?!.*value=\"Melon\".*value=\"Melon\").*")));
    }

    @Test
    void onlyAcceptedSuggestionsAreSaved() throws Exception {
        mvc.perform(post("/admin/guides/{id}/catalog", melon()).with(csrf())
                        .param("aliases[0].type", "COMPANY").param("aliases[0].value", "카카오엔터테인먼트")
                        .param("aliases[0].suggested", "true").param("aliases[0].accepted", "true")
                        .param("aliases[1].type", "SERVICE_NAME").param("aliases[1].value", "로엔")
                        .param("aliases[1].suggested", "true"))
                .andExpect(status().is3xxRedirection());
        List<ServiceSearchAlias> saved = aliases.findAllBySubscription_IdOrderById(melon());
        assertEquals(List.of("카카오엔터테인먼트"), saved.stream().map(ServiceSearchAlias::getValue).toList());
        assertEquals(SearchAliasType.COMPANY, saved.get(0).getType());
    }
}
