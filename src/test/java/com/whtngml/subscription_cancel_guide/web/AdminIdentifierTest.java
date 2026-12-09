package com.whtngml.subscription_cancel_guide.web;

import com.whtngml.subscription_cancel_guide.domain.IdentifierKind;
import com.whtngml.subscription_cancel_guide.domain.ServiceIdentifier;
import com.whtngml.subscription_cancel_guide.repository.ServiceIdentifierRepository;
import com.whtngml.subscription_cancel_guide.repository.SubscriptionRepository;
import com.whtngml.subscription_cancel_guide.service.GuideAdminService;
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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 관리자 서비스 식별자 (설계 2026-12-09-device-usage-server-design.md 6장)
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@WithMockUser(roles = "ADMIN")
class AdminIdentifierTest {

    @Autowired MockMvc mvc;
    @Autowired SubscriptionRepository subscriptions;
    @Autowired ServiceIdentifierRepository identifiers;
    @Autowired GuideAdminService guideAdminService;

    private Long id(String slug) {
        return subscriptions.findBySlug(slug).orElseThrow().getId();
    }

    @Test
    void addsNormalizedIdentifier() throws Exception {
        Long netflix = id("netflix");
        String base = "/admin/guides/" + netflix + "/identifiers";
        mvc.perform(post(base).with(csrf()).param("kind", "WEB_DOMAIN").param("value", " https://www.Netflix.com/ "))
                .andExpect(redirectedUrl(base))
                .andExpect(flash().attribute("message", "식별자를 추가했어요."));
        mvc.perform(get(base))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("netflix.com")))
                .andExpect(content().string(containsString("웹 사이트")));
    }

    @Test
    void rejectsDuplicateOnOtherServiceAndBlank() throws Exception {
        identifiers.save(new ServiceIdentifier(subscriptions.findBySlug("tving").orElseThrow(), IdentifierKind.ANDROID_PACKAGE, "net.cj.tving"));
        String base = "/admin/guides/" + id("netflix") + "/identifiers";
        mvc.perform(post(base).with(csrf()).param("kind", "ANDROID_PACKAGE").param("value", "net.cj.tving"))
                .andExpect(flash().attribute("error", "이미 다른 서비스에 등록된 값이에요."));
        mvc.perform(post(base).with(csrf()).param("kind", "ANDROID_PACKAGE").param("value", "  "))
                .andExpect(flash().attribute("error", "값을 입력해 주세요."));
        mvc.perform(post(base).with(csrf()).param("kind", "ANDROID_PACKAGE").param("value", "a".repeat(201)))
                .andExpect(flash().attribute("error", "값을 입력해 주세요."));
        assertEquals(1, identifiers.count());
    }

    @Test
    void deleteOnlyOwnServicesIdentifier() throws Exception {
        ServiceIdentifier tving = identifiers.save(new ServiceIdentifier(subscriptions.findBySlug("tving").orElseThrow(),
                IdentifierKind.WEB_DOMAIN, "tving.com"));
        mvc.perform(post("/admin/guides/{id}/identifiers/{identifierId}/delete", id("netflix"), tving.getId()).with(csrf()))
                .andExpect(status().isNotFound());
        mvc.perform(post("/admin/guides/{id}/identifiers/{identifierId}/delete", id("tving"), tving.getId()).with(csrf()))
                .andExpect(flash().attribute("message", "식별자를 지웠어요."));
        assertEquals(0, identifiers.count());
    }

    @Test
    void editPageLinksAndDeleteSubscriptionRemovesIdentifiers() throws Exception {
        Long melon = id("melon");
        mvc.perform(get("/admin/guides/{id}/edit", melon))
                .andExpect(content().string(containsString("/admin/guides/" + melon + "/identifiers")));
        identifiers.save(new ServiceIdentifier(subscriptions.findById(melon).orElseThrow(), IdentifierKind.WEB_DOMAIN, "melon.com"));
        guideAdminService.deleteSubscription(melon);
        assertTrue(identifiers.findByKindAndValue(IdentifierKind.WEB_DOMAIN, "melon.com").isEmpty());
    }
}
